package com.opsfactor.community.capability.masterdata.network.supplynetwork.domain;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.LaneNetwork.*;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.LaneRows.*;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonMappingException;
import jakarta.persistence.Entity;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** Regression checks for the Community wire format, schema and network projection. */
class LaneStoreTest {

    @Test
    void rejectsUnknownFieldsEvenWithLenientApplicationMapper() throws Exception {

        ObjectMapper mapper = new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        var config = new Config(List.of(new Lane("A", "B", true, 2d)), List.of(),
                List.of(new LanePolicy("base", "A", "B", false)));
        assertEquals(config, mapper.readValue(mapper.writeValueAsString(config), Config.class));
        assertThrows(JsonMappingException.class, () -> mapper.readValue(
                "{\"alternatives\":[]}", Config.class));
        assertThrows(JsonMappingException.class, () -> mapper.readValue(
                "{\"overrides\":[{\"materialPolicy\":\"ALL\"}]}", Config.class));

    }

    @Test
    void communityCreatesOnlyTheThreeLaneTablesAndRespectsVersionActivation() throws Exception {

        var configuration = new Configuration()
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:" + UUID.randomUUID())
                .setProperty("hibernate.hbm2ddl.auto", "create-drop");
        for (Class<?> type : LaneRows.class.getDeclaredClasses()) {
            if (type.isAnnotationPresent(Entity.class)) configuration.addAnnotatedClass(type);
        }
        try (var factory = configuration.buildSessionFactory(); var session = factory.openSession()) {
            var tables = session.createNativeQuery(
                    "select table_name from information_schema.tables where table_schema = 'PUBLIC'", String.class)
                    .getResultStream().collect(Collectors.toSet());
            assertEquals(Set.of("TRANSPORT_LANE", "TRANSPORT_LANE_POLICY", "TRANSPORT_NETWORK_POLICY"), tables);
            var transaction = session.beginTransaction();
            session.persist(new LaneRow(new Lane("A", "B", true, 3d)));
            session.persist(new NetworkPolicyRow(new NetworkPolicy("included", true)));
            session.persist(new LanePolicyRow(new LanePolicy("excluded", "A", "B", false)));
            session.persist(new LanePolicyRow(new LanePolicy("enabled", "A", "B", true)));
            transaction.commit();
            session.clear();

            LaneStore store = new LaneStore();
            var manager = LaneRegister.class.getDeclaredField("manager");
            manager.setAccessible(true);
            manager.set(store, session);
            LaneIndex index = store.index();
            var pair = new LaneIndex.Pair("A", "B");
            assertTrue(index.resolve("included", pair, null).active());
            assertFalse(index.resolve("included", pair, false).active());
            assertFalse(index.resolve("excluded", pair, true).active());
            assertTrue(index.resolve("enabled", pair, false).active());
            assertFalse(index.included("other", pair, false));
            assertTrue(index.resolve("other", pair, true).active());
            var lane = index.resolve("included", pair, null);
            assertEquals(3d, lane.leadTime(null));
            assertEquals(1d, lane.leadTime(1d));
            assertFalse(lane.hasMaterialPolicy());
            assertFalse(lane.permits("restricted", true, false));
        }

    }

}
