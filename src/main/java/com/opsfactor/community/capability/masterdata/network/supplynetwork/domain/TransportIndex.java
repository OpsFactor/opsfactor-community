package com.opsfactor.community.capability.masterdata.network.supplynetwork.domain;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportNetwork.*;
import java.io.Serializable;
import java.util.*;

/**
 * Immutable values resolved once for a planning run. A physical path does not
 * create stock balances or extra transfers at its intermediate terminals.
 */
public final class TransportIndex {

    public record Pair(String origin, String destination) implements Serializable {}
    public record Scope(String version, Pair lane) {}
    private record Service(LaneRoute route, List<RouteStep> steps) {}
    private record Charge(String leg, String vehicle) {}

    private final Map<Pair, Set<String>> fleets = new HashMap<>();
    private final Map<Pair, Lane> lanes = new LinkedHashMap<>();
    private final Map<String, Leg> legs = new HashMap<>();
    private final Map<Pair, Map<Integer, Service>> routes = new HashMap<>();
    private final Map<Scope, LanePolicy> policies = new HashMap<>();
    private final Map<Scope, Map<Integer, Boolean>> switches = new HashMap<>();
    private final Map<Pair, Set<String>> materials = new HashMap<>();
    private final Map<Charge, Double> tariffs = new HashMap<>();
    private final Map<String, Boolean> defaults = new HashMap<>();

    /** Keys are validated before indexing. Never silently replace a duplicate input. */
    static void require(boolean valid, String detail) {

        if (!valid) throw new IllegalArgumentException(detail);

    }

    private static void amount(Double value, String field) {

        require(value == null || Double.isFinite(value) && value >= 0, field + " must be finite and non-negative.");

    }

    private static int number(Integer id) {

        require(id != null && id > 0, "Route number and step sequence must be positive integers.");
        return id;

    }

    private Pair lane(String origin, String destination) {

        Pair key = new Pair(origin, destination);
        require(lanes.containsKey(key), "Unknown transportation lane " + key);
        return key;

    }

    /** All lists are complete persisted snapshots, or the post-change candidate. */
    public TransportIndex(Config config) {

        for (Lane row : config.lanes()) {
            Pair pair = new Pair(row.originId(), row.destinationId());
            require(!pair.origin.equals(pair.destination), "Identical lane endpoints " + pair);
            require(row.active() != null, "Missing active flag " + pair);
            amount(row.leadTimeDays(), "Lane lead time");
            lanes.put(pair, row);
        }
        for (Leg leg : config.legs()) {
            require(!leg.originId().equals(leg.destinationId()), "Identical endpoints on leg " + leg.legId());
            require(leg.mode() != null && leg.transitDays() != null, "Mode and transit days required on leg " + leg.legId());
            amount(leg.transitDays(), "Transit days");
            amount(leg.distanceKm(), "Leg distance");
            amount(leg.tripCost(), "Leg trip cost");
            legs.put(leg.legId(), leg);
        }
        for (VehicleCost tariff : config.vehicleCosts()) {
            require(legs.containsKey(tariff.legId()), "Unknown leg " + tariff.legId());
            require(tariff.tripCost() != null, "Vehicle cost is required.");
            amount(tariff.tripCost(), "Vehicle cost");
            vehiclesByLeg.computeIfAbsent(tariff.legId(), ignored -> new HashSet<>()).add(tariff.vehicleTypeId());
            tariffs.put(new Charge(tariff.legId(), tariff.vehicleTypeId()), tariff.tripCost());
        }
        for (LaneRoute route : config.alternatives()) {
            Pair key = lane(route.originId(), route.destinationId());
            require(route.primaryMode() != null && route.active() != null, "Primary mode and active flag required " + key);
            amount(route.tripCost(), "Route trip cost");
            amount(route.capacityPerPeriod(), "Route capacity per period");
            amount(route.tripCapacity(), "Quantity per trip");
            require(route.tripCapacity() == null || route.tripCapacity() > 0, "Quantity per trip must be positive.");
            amount(route.leadTimeDays(), "Route lead time");
            routes.computeIfAbsent(key, ignored -> new TreeMap<>())
                    .put(number(route.alternativeNumber()), new Service(route, new ArrayList<>()));
        }
        for (RouteStep step : config.steps()) {
            Pair pair = lane(step.originId(), step.destinationId());
            Service service = service(pair, step.alternativeNumber());
            require(legs.containsKey(step.legId()), "Unknown leg " + step.legId());
            number(step.sequence());
            amount(step.transferDays(), "Transfer days");
            service.steps.add(step);
        }
        routes.forEach((pair, entries) -> entries.values().forEach(route -> validateChain(pair, route)));
        for (NetworkPolicy row : config.versions()) {
            require(row.includeUnspecified() != null, "Missing includeUnspecified on " + row.versionId());
            defaults.put(row.versionId(), row.includeUnspecified());
        }
        for (LaneFleet row : config.fleets()) {
            fleets.computeIfAbsent(lane(row.originId(), row.destinationId()), ignored -> new HashSet<>()).add(row.fleetId());
        }
        for (LaneMaterial row : config.materials()) {
            materials.computeIfAbsent(lane(row.originId(), row.destinationId()), ignored -> new HashSet<>()).add(row.materialId());
        }
        for (RouteSwitch row : config.switches()) {
            Pair pair = lane(row.originId(), row.destinationId());
            service(pair, row.alternativeNumber());
            require(row.active() != null, "Route switch requires an active flag.");
            switches.computeIfAbsent(new Scope(row.versionId(), pair), ignored -> new HashMap<>())
                    .put(row.alternativeNumber(), row.active());
        }
        for (LanePolicy row : config.overrides()) {
            Pair pair = lane(row.originId(), row.destinationId());
            require(row.active() != null && row.materialPolicy() != null, "Missing lane policy " + pair);
            Scope scope = new Scope(row.versionId(), pair);
            policies.put(scope, row);
        }

    }

    private Service service(Pair key, Integer id) {

        Service value = routes.getOrDefault(key, Map.of()).get(number(id));
        require(value != null, "Unknown Transportation Lane Route " + key + " #" + id);
        return value;

    }

    /** Numbering may leave gaps (10, 20...). Every connection must be directed and continuous. */
    private void validateChain(Pair pair, Service service) {

        if (service.steps.isEmpty()) return;
        service.steps.sort(Comparator.comparing(RouteStep::sequence));
        String previous = pair.origin;
        Set<String> visited = new HashSet<>(Set.of(previous));
        boolean containsPrimary = false;
        for (RouteStep step : service.steps) {
            Leg leg = legs.get(step.legId());
            require(leg.originId().equals(previous) && visited.add(leg.destinationId()),
                    "Disconnected or cyclic route " + pair + " at step " + step.sequence() + ", expected origin " + previous);
            previous = leg.destinationId();
            containsPrimary |= leg.mode() == service.route.primaryMode();
        }
        require(previous.equals(pair.destination), "Route must end at " + pair.destination);
        require(containsPrimary, "Primary mode must occur in a leg of " + pair);

    }

    private boolean enabled(Scope scope, Service service) {

        return switches.getOrDefault(scope, Map.of()).getOrDefault(service.route.alternativeNumber(), service.route.active());

    }

    public Set<Pair> pairs() {

        return Collections.unmodifiableSet(lanes.keySet());

    }

    /** No policy preserves the previous behaviour of an existing version-specific lane. */
    public boolean included(String version, Pair pair, boolean existing) {

        LanePolicy policy = policies.get(new Scope(version, pair));
        return policy != null ? policy.active() : existing || defaults.getOrDefault(version, false);

    }

    /** Keep the available routes in the projection. Only realized allocations are persisted. */
    public record Plan(boolean active, MaterialPolicy policy, Set<String> materials, Set<String> fleets, Quote standard,
                       List<Quote> routes, Map<Integer, Map<String, Quote>> byVehicle) implements Serializable {

        public boolean permits(String material, boolean registered, boolean original) {

            if (!active) return false;
            if (policy == null) return original;
            return switch (policy) {
                case ALL -> true;
                case LANE -> materials.contains(material);
                case VERSION -> registered;
            };

        }

    }

    public Plan resolve(String version, Pair pair, Boolean existingActive) {

        Lane lane = lanes.get(pair);
        Scope scope = new Scope(version, pair);
        LanePolicy policy = policies.get(scope);
        boolean active = policy != null ? policy.active()
                : existingActive != null ? existingActive : defaults.getOrDefault(version, false) && lane.active();
        List<Service> choices = routes.getOrDefault(pair, Map.of()).values().stream()
                .filter(candidate -> enabled(scope, candidate))
                .toList();
        active &= !routes.containsKey(pair) || !choices.isEmpty();
        List<Quote> options = new ArrayList<>();
        Map<Integer, Map<String, Quote>> prices = new HashMap<>();
        if (active) {
            for (Service candidate : choices) {
                Quote base = quote(lane, candidate, null, true);
                options.add(base);
                Map<String, Quote> specialized = new HashMap<>();
                for (RouteStep step : candidate.steps) {
                    for (String vehicle : vehiclesByLeg.getOrDefault(step.legId(), Set.of())) {
                        specialized.computeIfAbsent(vehicle, id -> quote(lane, candidate, id, true));
                    }
                }
                prices.put(base.alternativeNumber(), specialized);
            }
        }
        // A lane-only consumer must never choose a route based on insertion order.
        Quote standard = options.size() == 1 ? options.getFirst() : quote(lane, null, null, active);
        return new Plan(active, policy == null ? null : policy.materialPolicy(),
                materials.getOrDefault(pair, Set.of()), fleets.getOrDefault(pair, Set.of()), standard,
                List.copyOf(options), prices);

    }

    private final Map<String, Set<String>> vehiclesByLeg = new HashMap<>();

    /** Missing and zero are distinct. Never add a complete itinerary price to a partial sum. */
    private Quote quote(Lane lane, Service selected, String vehicle, boolean active) {

        if (selected == null) return new Quote(active, null, null, lane.leadTimeDays(), null, "NONE", null, null, null);
        LaneRoute route = selected.route;
        double total = 0;
        double days = 0;
        int priced = 0;
        for (RouteStep step : selected.steps) {
            Leg leg = legs.get(step.legId());
            days += leg.transitDays() + (step.transferDays() == null ? 0 : step.transferDays());
            Double cost = tariffs.getOrDefault(new Charge(leg.legId(), vehicle), leg.tripCost());
            if (cost != null) {
                total += cost;
                priced++;
            }
        }
        amount(days, "Total transit");
        amount(total, "Total cost");
        boolean complete = priced > 0 && priced == selected.steps.size();
        boolean partial = !complete && priced > 0;
        Double cost = complete ? Double.valueOf(total) : route.tripCost();
        String source = complete ? "LEGS" : cost != null ? "ROUTE" : partial ? "INCOMPLETE" : "NONE";
        String warning = partial ? "Partial leg cost coverage " + priced + "/" + selected.steps.size()
                + (cost == null ? ". Missing full route cost." : ". Using full route cost.") : null;
        Double lead = !selected.steps.isEmpty() ? Double.valueOf(days)
                : route.leadTimeDays() != null ? route.leadTimeDays() : lane.leadTimeDays();
        return new Quote(active, route.alternativeNumber(), route.primaryMode(), lead, cost, source, warning,
                route.capacityPerPeriod(), route.tripCapacity());

    }

    /** Inspect a candidate even before selecting it for planning. */
    public Quote preview(Selection selection, Boolean existingActive) {

        Pair pair = lane(selection.originId(), selection.destinationId());
        if (selection.alternativeNumber() == null) {
            Plan plan = resolve(selection.versionId(), pair, existingActive);
            require(plan.routes().size() <= 1, "Choose a route number for preview.");
            if (selection.vehicleTypeId() == null || plan.routes().isEmpty()) return plan.standard;
            return plan.byVehicle.get(plan.standard.alternativeNumber()).getOrDefault(selection.vehicleTypeId(), plan.standard);
        }
        Service route = service(pair, selection.alternativeNumber());
        Scope scope = new Scope(selection.versionId(), pair);
        return quote(lanes.get(pair), route, selection.vehicleTypeId(),
                resolve(scope.version, pair, existingActive).active() && enabled(scope, route));

    }

}
