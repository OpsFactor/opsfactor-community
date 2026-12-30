package com.opsfactor.community.capability.masterdata.network.supplynetwork.domain;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.LaneIndex.Pair;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.projection.SupplyNetworkCacheInvalidation;
import org.springframework.beans.factory.annotation.Autowired;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.util.function.*;
import java.util.stream.Collectors;

import static com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.LaneIndex.require;

/** Shared batching, optimistic delete and projection of the directed pairs. */
@Transactional(readOnly = true)
public abstract class LaneRegister {

    @PersistenceContext
    protected EntityManager manager;

    @Autowired
    private SupplyNetworkCacheInvalidation invalidation;
    /** Query once per collection. Keep managed rows for dirty checking of an update. */
    protected <R> List<R> rows(Class<R> type) {

        return manager.createQuery("select r from " + type.getAnnotation(jakarta.persistence.Entity.class).name()
                + " r", type).getResultList();

    }

    /** Remove only exact rows. A stale selection cannot remove a concurrent edit. */
    protected <T, R> List<T> apply(List<T> changes, boolean remove, Class<R> type,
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

    /** The effective availability may change in any version, including those without explicit overrides. */
    protected void invalidate() {

        manager.flush();
        invalidation.versions(new HashSet<>(manager.createQuery("select v.id from SupplyNetworkVersion v", String.class).getResultList()));

    }

    protected Set<String> ids(String entity, Set<String> referenced) {

        if (referenced.isEmpty()) return Set.of();
        return new HashSet<>(manager.createQuery("select m.id from " + entity + " m where m.id in :ids", String.class)
                .setParameter("ids", referenced).getResultList());

    }

    protected abstract LaneIndex index();

    /**
     * Build version views for shared pairs even without a stored override. Restrict
     * the endpoints to the same locations as the original projection query.
     */
    public List<TransportationLane> effective(SupplyNetworkVersion version, Collection<TransportationLane> original,
                               Collection<Location> origins, Collection<Location> destinations) {

        List<TransportationLane> result = new ArrayList<>(original);
        if (manager.createQuery("select l.originId from NetworkLane l", String.class).setMaxResults(1)
                .getResultList().isEmpty()) return result;
        LaneIndex index = index();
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
