package com.opsfactor.community.capability.masterdata.network.supplynetwork.domain;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportNetwork.*;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportRows.*;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportIndex.Pair;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.projection.SupplyNetworkCacheInvalidation;
import org.springframework.beans.factory.annotation.Autowired;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.util.function.*;
import java.util.stream.Collectors;

import static com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportIndex.require;

/**
 * Batch register shared by the planning projection, REST and MCP. The graph is
 * checked as a whole so changing a reusable leg cannot break an existing route.
 * No record outside the explicit patch is replaced or removed.
 */
@Service
@Transactional(readOnly = true)
public class TransportStore {

    @PersistenceContext
    private EntityManager manager;

    @Autowired
    private SupplyNetworkCacheInvalidation invalidation;
    /** Query once per collection. Keep managed rows for dirty checking of an update. */
    private <R> List<R> rows(Class<R> type) {

        return manager.createQuery("select r from " + type.getAnnotation(jakarta.persistence.Entity.class).name()
                + " r", type).getResultList();

    }

    public Config load() {

        return new Config(
                rows(LaneRow.class).stream().map(LaneRow::value).toList(),
                rows(LegRow.class).stream().map(LegRow::value).toList(),
                rows(LaneRouteRow.class).stream().map(LaneRouteRow::value).toList(),
                rows(RouteStepRow.class).stream().map(RouteStepRow::value).toList(),
                rows(VehicleCostRow.class).stream().map(VehicleCostRow::value).toList(),
                rows(NetworkPolicyRow.class).stream().map(NetworkPolicyRow::value).toList(),
                rows(LanePolicyRow.class).stream().map(LanePolicyRow::value).toList(),
                rows(RouteSwitchRow.class).stream().map(RouteSwitchRow::value).toList(),
                rows(LaneMaterialRow.class).stream().map(LaneMaterialRow::value).toList(),
                rows(LaneFleetRow.class).stream().map(LaneFleetRow::value).toList());

    }

    /** Remove only exact rows. A stale selection cannot remove a concurrent edit. */
    private <T, R> List<T> apply(List<T> changes, boolean remove, Class<R> type,
                                 Function<R, T> value, Function<T, List<?>> key,
                                 Function<T, R> create, BiConsumer<R, T> update) {

        Map<List<?>, R> existing = new LinkedHashMap<>();
        for (R row : rows(type)) existing.put(key.apply(value.apply(row)), row);
        Set<List<?>> submitted = new HashSet<>();
        if (changes != null) {
            for (T row : changes) {
                require(row != null, "Null row in " + type.getSimpleName());
                List<?> identity = key.apply(row);
                for (Object part : identity) {
                    require(part != null && (!(part instanceof String text)
                            || !text.isBlank() && text.equals(text.strip()) && text.length() <= 100),
                            "Every key is required, trimmed and limited to 100 characters: " + identity);
                }
                require(submitted.add(identity), "Duplicate " + type.getSimpleName() + " " + identity);
                R before = existing.get(identity);
                if (remove) {
                    require(before != null && row.equals(value.apply(before)), "Missing or changed row " + identity);
                    manager.remove(before);
                    existing.remove(identity);
                } else if (before == null) {
                    R added = create.apply(row);
                    manager.persist(added);
                    existing.put(identity, added);
                } else {
                    update.accept(before, row);
                }
            }
        }
        return existing.values().stream().map(value).toList();

    }

    /** A serializable transaction also covers concurrent changes to a shared leg and its referencing routes. */
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public Config change(Config patch, boolean remove) {

        require(patch != null, "Missing transport network changes.");
        Config candidate = new Config(
                apply(patch.lanes(), remove, LaneRow.class, LaneRow::value,
                        item -> Arrays.asList(item.originId(), item.destinationId()),
                        LaneRow::new, LaneRow::update),
                apply(patch.legs(), remove, LegRow.class, LegRow::value,
                        item -> Arrays.asList(item.legId()),
                        LegRow::new, LegRow::update),
                apply(patch.alternatives(), remove, LaneRouteRow.class, LaneRouteRow::value,
                        item -> Arrays.asList(item.originId(), item.destinationId(), item.alternativeNumber()),
                        LaneRouteRow::new, LaneRouteRow::update),
                apply(patch.steps(), remove, RouteStepRow.class, RouteStepRow::value,
                        item -> Arrays.asList(item.originId(), item.destinationId(), item.alternativeNumber(), item.sequence()),
                        RouteStepRow::new, RouteStepRow::update),
                apply(patch.vehicleCosts(), remove, VehicleCostRow.class, VehicleCostRow::value,
                        item -> Arrays.asList(item.legId(), item.vehicleTypeId()),
                        VehicleCostRow::new, VehicleCostRow::update),
                apply(patch.versions(), remove, NetworkPolicyRow.class, NetworkPolicyRow::value,
                        item -> Arrays.asList(item.versionId()),
                        NetworkPolicyRow::new, NetworkPolicyRow::update),
                apply(patch.overrides(), remove, LanePolicyRow.class, LanePolicyRow::value,
                        item -> Arrays.asList(item.versionId(), item.originId(), item.destinationId()),
                        LanePolicyRow::new, LanePolicyRow::update),
                apply(patch.switches(), remove, RouteSwitchRow.class, RouteSwitchRow::value,
                        item -> Arrays.asList(item.versionId(), item.originId(), item.destinationId(), item.alternativeNumber()),
                        RouteSwitchRow::new, RouteSwitchRow::update),
                apply(patch.materials(), remove, LaneMaterialRow.class, LaneMaterialRow::value,
                        item -> Arrays.asList(item.originId(), item.destinationId(), item.materialId()),
                        LaneMaterialRow::new, (row, item) -> { /* key-only relationship */ }),
                apply(patch.fleets(), remove, LaneFleetRow.class, LaneFleetRow::value,
                        item -> Arrays.asList(item.originId(), item.destinationId(), item.fleetId()),
                        LaneFleetRow::new, (row, item) -> { /* key-only relationship */ }));
        validate(candidate);
        manager.flush();
        invalidation.versions(new HashSet<>(manager.createQuery("select v.id from SupplyNetworkVersion v", String.class).getResultList()));
        return candidate;

    }

    /** Expose edition-specific equipment only where the corresponding master is registered. */
    private boolean logistics() {

        return manager.getMetamodel().getEntities().stream().anyMatch(entity -> entity.getName().equals("VehicleType"));
    }

    private List<Option> options(String entity) {

        return manager.createQuery("select m.id, m.descricao from " + entity + " m order by m.id", Object[].class)
                .getResultList().stream().map(row -> new Option((String) row[0], (String) row[1])).toList();

    }

    private Map<String, ModalTransporte> vehicleModes() {

        Map<String, ModalTransporte> result = new TreeMap<>();
        if (logistics()) {
            for (Object[] row : manager.createQuery("select t.id, t.modalTransporte from VehicleType t", Object[].class).getResultList()) {
                result.put((String) row[0], row[1] == null ? ModalTransporte.RODOVIARIO : (ModalTransporte) row[1]);
            }
        }
        return result;

    }

    /** A single source for the permission-scoped selectors in the UI and MCP. */
    public Options options() {

        List<Option> locations = manager.createQuery(
                "select l.id, l.descricao, l.tipoLocation from Location l order by l.id", Object[].class)
                .getResultList().stream().map(row -> new Option((String) row[0],
                        Objects.toString(row[1], "") + " (" + Objects.toString(row[2], "INTERNA") + ")")).toList();
        return new Options(locations, options("SupplyNetworkVersion"), options("Material"),
                vehicleModes().entrySet().stream().map(entry -> new Option(entry.getKey(), entry.getValue().label())).toList(),
                logistics() ? options("Fleet") : List.of());

    }

    private Set<String> ids(String entity, Set<String> referenced) {

        if (referenced.isEmpty()) return Set.of();
        return new HashSet<>(manager.createQuery("select m.id from " + entity + " m where m.id in :ids", String.class)
                .setParameter("ids", referenced).getResultList());

    }

    /** Verify references in groups. Loading a location per step would cause N+1 selects. */
    private void validate(Config config) {

        new TransportIndex(config);
        Set<String> locations = new HashSet<>();
        for (Lane lane : config.lanes()) {
            locations.add(lane.originId());
            locations.add(lane.destinationId());
        }
        Map<String, Leg> legs = new HashMap<>();
        for (Leg leg : config.legs()) {
            legs.put(leg.legId(), leg);
            locations.add(leg.originId());
            locations.add(leg.destinationId());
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
                            + " cannot start or end at a Transshipment Point. Use a Transportation Leg.");
        }
        for (Leg leg : legs.values()) {
            require(terminals.contains(leg.originId()) || terminals.contains(leg.destinationId()),
                    "Leg " + leg.legId() + " requires a Transshipment Point at origin or destination.");
        }
        Set<String> versionIds = new HashSet<>();
        config.versions().forEach(row -> versionIds.add(row.versionId()));
        config.switches().forEach(row -> versionIds.add(row.versionId()));
        config.overrides().forEach(row -> versionIds.add(row.versionId()));
        versionIds.removeAll(ids("SupplyNetworkVersion", versionIds));
        require(versionIds.isEmpty(), "Unknown supply network versions " + versionIds);
        Set<String> materials = config.materials().stream().map(LaneMaterial::materialId).collect(Collectors.toSet());
        materials.removeAll(ids("Material", materials));
        require(materials.isEmpty(), "Unknown materials " + materials);
        if (!logistics()) {
            require(config.vehicleCosts().isEmpty() && config.fleets().isEmpty()
                    && config.legs().stream().noneMatch(leg -> leg.tripCost() != null || leg.distanceKm() != null)
                    && config.alternatives().stream().noneMatch(route -> route.tripCost() != null),
                    "Fleet, cost and distance fields require Enterprise.");
            return;
        }
        Set<String> fleetIds = config.fleets().stream().map(LaneFleet::fleetId).collect(Collectors.toSet());
        fleetIds.removeAll(ids("Fleet", fleetIds));
        require(fleetIds.isEmpty(), "Unknown fleets " + fleetIds);
        if (!config.vehicleCosts().isEmpty()) {
            Map<String, ModalTransporte> modes = vehicleModes();
            for (VehicleCost charge : config.vehicleCosts()) {
                require(modes.get(charge.vehicleTypeId()) == legs.get(charge.legId()).mode(),
                        "Vehicle " + charge.vehicleTypeId() + " missing or incompatible with leg " + charge.legId());
            }
        }

    }

    public Quote preview(Selection selection) {

        require(selection != null && selection.versionId() != null
                && ids("SupplyNetworkVersion", Set.of(selection.versionId())).size() == 1, "Unknown supply network version.");
        // A previously imported version binding also participates in the effective activation.
        List<Boolean> previous = manager.createQuery(
                "select coalesce(t.ativo, true) from TransportationLane t where t.linhaTransporteCompositeKey.versaoMalha.id = :version "
                        + "and t.linhaTransporteCompositeKey.locationOrigem.id = :origin "
                        + "and t.linhaTransporteCompositeKey.locationDestino.id = :destination", Boolean.class)
                .setParameter("version", selection.versionId())
                .setParameter("origin", selection.originId())
                .setParameter("destination", selection.destinationId()).getResultList();
        Quote quote = new TransportIndex(load()).preview(selection, previous.isEmpty() ? null : previous.getFirst());
        if (selection.vehicleTypeId() != null) {
            ModalTransporte mode = vehicleModes().get(selection.vehicleTypeId());
            require(mode != null && (quote.primaryMode() == null || quote.primaryMode() == mode),
                    "Vehicle mode must match the primary mode of the Transportation Lane Route.");
        }
        return quote;

    }

    /**
     * Build version views for shared pairs even without a stored override. Restrict
     * the endpoints to the same locations as the original projection query.
     */
    public List<TransportationLane> effective(SupplyNetworkVersion version, Collection<TransportationLane> original,
                               Collection<Location> origins, Collection<Location> destinations) {

        List<TransportationLane> result = new ArrayList<>(original);
        if (manager.createQuery("select l.originId from NetworkLane l", String.class).setMaxResults(1)
                .getResultList().isEmpty()) return result;
        TransportIndex index = new TransportIndex(load());
        Map<String, Location> from = origins.stream().collect(Collectors.toMap(Location::getId, Function.identity()));
        Map<String, Location> to = destinations.stream().collect(Collectors.toMap(Location::getId, Function.identity()));
        Map<Pair, TransportationLane> existing = new HashMap<>();
        for (TransportationLane lane : original) {
            existing.put(new Pair(lane.getLocationOrigem().getId(), lane.getLocationDestino().getId()), lane);
        }
        for (Pair pair : index.pairs()) {
            TransportationLane lane = existing.get(pair);
            Boolean previous = lane == null ? null : lane.getAtivoCadastrado() == null || lane.getAtivoCadastrado();
            if (lane == null) {
                if (!from.containsKey(pair.origin()) || !to.containsKey(pair.destination())
                        || !index.included(version.getId(), pair, false)) continue;
                lane = new TransportationLane(new TransportationLane.LinhaTransporteCompositeKey(
                        version, from.get(pair.origin()), to.get(pair.destination())));
                result.add(lane);
            }
            lane.setTransportPlan(index.resolve(version.getId(), pair, previous));
        }
        return result;

    }

}
