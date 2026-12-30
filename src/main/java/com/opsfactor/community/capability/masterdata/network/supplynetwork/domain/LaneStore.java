package com.opsfactor.community.capability.masterdata.network.supplynetwork.domain;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.LaneNetwork.*;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.LaneRows.*;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

import static com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.LaneIndex.require;

/** Batch updates of shared lanes, version defaults and explicit activation decisions. */
@Service
@Transactional(readOnly = true)
public class LaneStore extends LaneRegister {

    @Override
    protected LaneIndex index() {

        return new LaneIndex(load());

    }

    public Config load() {

        return new Config(
                rows(LaneRow.class).stream().map(LaneRow::value).toList(),
                rows(NetworkPolicyRow.class).stream().map(NetworkPolicyRow::value).toList(),
                rows(LanePolicyRow.class).stream().map(LanePolicyRow::value).toList());

    }

    /** Check references and activation against a single consistent snapshot. */
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public Config change(Config patch, boolean remove) {

        require(patch != null, "Missing transport network changes.");
        Config candidate = new Config(
                apply(patch.lanes(), remove, LaneRow.class, LaneRow::value,
                        item -> Arrays.asList(item.originId(), item.destinationId()),
                        LaneRow::new, LaneRow::update),
                apply(patch.versions(), remove, NetworkPolicyRow.class, NetworkPolicyRow::value,
                        item -> Arrays.asList(item.versionId()),
                        NetworkPolicyRow::new, NetworkPolicyRow::update),
                apply(patch.overrides(), remove, LanePolicyRow.class, LanePolicyRow::value,
                        item -> Arrays.asList(item.versionId(), item.originId(), item.destinationId()),
                        LanePolicyRow::new, LanePolicyRow::update));
        validate(candidate);
        invalidate();
        return candidate;

    }

    private List<Option> options(String entity) {

        return manager.createQuery("select m.id, m.descricao from " + entity + " m order by m.id", Object[].class)
                .getResultList().stream().map(row -> new Option((String) row[0], (String) row[1])).toList();

    }

    /** A single source for the permission-scoped selectors in the UI and MCP. */
    public Options options() {

        List<Option> locations = manager.createQuery(
                "select l.id, l.descricao, l.tipoLocation from Location l order by l.id", Object[].class)
                .getResultList().stream().map(row -> new Option((String) row[0],
                        Objects.toString(row[1], "") + " (" + Objects.toString(row[2], "INTERNA") + ")")).toList();
        return new Options(locations, options("SupplyNetworkVersion"));

    }

    /** Verify references in groups. Loading a location per lane would cause N+1 selects. */
    private void validate(Config config) {

        new LaneIndex(config);
        Set<String> locations = new HashSet<>();
        for (Lane lane : config.lanes()) {
            locations.add(lane.originId());
            locations.add(lane.destinationId());
        }
        Set<String> terminals = new HashSet<>();
        if (!locations.isEmpty()) {
            for (Object[] row : manager.createQuery(
                    "select l.id, l.tipoLocation from Location l where l.id in :ids", Object[].class)
                    .setParameter("ids", new HashSet<>(locations)).getResultList()) {
                locations.remove(row[0]);
                if (row[1] == Location.TipoLocation.PONTO_TRANSBORDO) terminals.add((String) row[0]);
            }
        }
        require(locations.isEmpty(), "Unknown locations " + locations);
        for (Lane lane : config.lanes()) {
            require(!terminals.contains(lane.originId()) && !terminals.contains(lane.destinationId()),
                    "Transportation Lane " + lane.originId() + " -> " + lane.destinationId()
                            + " cannot start or end at a Transshipment Point.");
        }
        Set<String> versionIds = new HashSet<>();
        config.versions().forEach(row -> versionIds.add(row.versionId()));
        config.overrides().forEach(row -> versionIds.add(row.versionId()));
        versionIds.removeAll(ids("SupplyNetworkVersion", versionIds));
        require(versionIds.isEmpty(), "Unknown supply network versions " + versionIds);

    }

}
