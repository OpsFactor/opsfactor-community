package com.opsfactor.community.web.restcontroller.configuration;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportNetwork.*;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportStore;
import org.springframework.security.access.annotation.Secured;
import org.springframework.web.bind.annotation.*;

/** Authenticated register and cost preview. A patch can carry a complete multi-step itinerary. */
@RestController
@RequestMapping("api/secured/transport-network")
@Secured({"ROLE_ADMIN", "ROLE_SUPPLY_PLANNING_CONFIGURATION"})
public class TransportNetworkController {

    private final TransportStore store;

    public TransportNetworkController(TransportStore store) {

        this.store = store;

    }

    @GetMapping("/config")
    public Config config() {

        return store.load();

    }

    @GetMapping("/options")
    public Options options() {

        return store.options();

    }

    @PostMapping("/config/upsert")
    public Config upsert(@RequestBody Config patch) {

        return store.change(patch, false);

    }

    @PostMapping("/config/delete")
    public Config delete(@RequestBody Config rows) {

        return store.change(rows, true);

    }

    @PostMapping("/preview")
    public Quote preview(@RequestBody Selection selection) {

        return store.preview(selection);

    }

}
