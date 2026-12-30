package com.opsfactor.community.capability.masterdata.network.supplynetwork.domain;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportNetwork.*;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportRows.*;
import jakarta.persistence.Entity;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Verify ORM identity and planning reads with an isolated database. */
class TransportStoreTest {

    @Test
    void roundTripsNaturalKeysAndReusesTheSameLegInTwoServices() throws Exception {

        var configuration = new Configuration()
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:" + UUID.randomUUID())
                .setProperty("hibernate.hbm2ddl.auto", "create-drop");
        for (Class<?> type : TransportRows.class.getDeclaredClasses()) {
            if (type.isAnnotationPresent(Entity.class)) configuration.addAnnotatedClass(type);
        }
        try (var factory = configuration.buildSessionFactory(); var session = factory.openSession()) {
            var transaction = session.beginTransaction();
            session.persist(new LaneRow(new Lane("O", "D", true, null)));
            session.persist(new LegRow(new Leg("a", "O", "T", ModalTransporte.RODOVIARIO, 1.0, null, null)));
            session.persist(new LegRow(new Leg("b", "T", "D", ModalTransporte.AEREO, 0.5, null, null)));
            for (int number : List.of(1, 2)) {
                session.persist(new LaneRouteRow(new LaneRoute("O", "D", number, ModalTransporte.AEREO,
                        true, null, null, 7.0, null)));
                session.persist(new RouteStepRow(new RouteStep("O", "D", number, 1, "a", null)));
                session.persist(new RouteStepRow(new RouteStep("O", "D", number, 2, "b", 0.5)));
            }
            session.persist(new NetworkPolicyRow(new NetworkPolicy("base", true)));
            transaction.commit();
            session.clear();
            TransportStore register = new TransportStore();
            var field = TransportStore.class.getDeclaredField("manager");
            field.setAccessible(true);
            field.set(register, session);
            Config stored = register.load();
            assertEquals(2, stored.legs().size());
            assertEquals(4, stored.steps().size());
            var selected = new TransportIndex(stored).resolve("base", new TransportIndex.Pair("O", "D"), null);
            assertEquals(2, selected.routes().size());
            assertEquals(2.0, selected.routes().getFirst().leadTimeDays());
            assertEquals(7.0, selected.routes().getLast().capacityPerPeriod());
        }

    }

}
