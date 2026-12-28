package com.opsfactor.community.capability.masterdata.network.supplynetwork.projection;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.SupplyNetworkVersion;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.interceptor.CacheOperationInvocationContext;
import org.springframework.cache.interceptor.CacheResolver;
import org.springframework.cache.interceptor.SimpleKey;
import org.springframework.cache.support.NoOpCache;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Repository eviction resolver. A change in a lane or a version affects the
 * selected keys and the unscoped catalog. Changes to shared data invalidate
 * every dependent network. No cache is cleared by a rolled-back transaction.
 */
@Component
public class SupplyNetworkCacheInvalidation implements CacheResolver {

    private final CacheManager manager;

    public SupplyNetworkCacheInvalidation(CacheManager manager) {

        this.manager = manager;

    }

    /** Implemented by version-scoped lanes in each edition. */
    public interface Versioned {

        SupplyNetworkVersion getVersaoMalha();

    }

    /** Merge invalidations across all batches participating in the same transaction. */
    private final class Changes implements TransactionSynchronization {

        private final Set<String> clear = new LinkedHashSet<>();
        private final Set<String> ids = new LinkedHashSet<>();

        @Override
        public void afterCommit() {

            clear.forEach(name -> Objects.requireNonNull(manager.getCache(name)).clear());
            if (!ids.isEmpty() && !clear.contains("supplyNetworkProjection")) {
                Cache network = Objects.requireNonNull(manager.getCache("supplyNetworkProjection"));
                network.evict(SimpleKey.EMPTY);
                ids.forEach(network::evict);
            }

        }

    }

    private void schedule(Set<String> names, Set<String> ids) {

        boolean deferred = TransactionSynchronizationManager.isSynchronizationActive();
        Changes changes = deferred ? TransactionSynchronizationManager.getSynchronizations().stream()
                .filter(Changes.class::isInstance).map(Changes.class::cast).findFirst().orElseGet(() -> {
                    Changes pending = new Changes();
                    TransactionSynchronizationManager.registerSynchronization(pending);
                    return pending;
                }) : new Changes();
        changes.clear.addAll(names);
        changes.ids.addAll(ids);
        if (!deferred) changes.afterCommit();

    }

    public void versions(Set<String> ids) {

        schedule(Set.of(), ids);

    }

    /** Spring calls clear on this write-only cache handle only after a successful repository operation. */
    @Override
    public Collection<? extends Cache> resolveCaches(CacheOperationInvocationContext<?> context) {

        Set<String> names = context.getOperation().getCacheNames();
        Set<String> ids = new LinkedHashSet<>();
        if (names.equals(Set.of("supplyNetworkProjection")) && context.getArgs().length > 0) {
            Object argument = context.getArgs()[0];
            Iterable<?> rows = argument instanceof Iterable<?> batch ? batch : List.of(argument);
            for (Object row : rows) {
                if (row instanceof SupplyNetworkVersion version) ids.add(version.getId());
                else if (row instanceof Versioned scoped) ids.add(scoped.getVersaoMalha().getId());
                else {
                    ids.clear();
                    break;
                }
            }
        }
        return List.of(new NoOpCache("supplyNetworkInvalidation") {
            @Override
            public void clear() {

                if (ids.isEmpty()) schedule(names, Set.of());
                else versions(ids);

            }
        });

    }

}
