package com.opsfactor.community.web.restcontroller.configuration;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.LaneNetwork.*;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.LaneStore;
import org.springframework.security.access.annotation.Secured;
import org.springframework.web.bind.annotation.*;

/** Shared transportation lanes and network version activation. */
@RestController
@RequestMapping("api/secured/transport-network")
@Secured({"ROLE_ADMIN", "ROLE_SUPPLY_PLANNING_CONFIGURATION"})
public class LaneNetworkController {

    private final LaneStore store;

    public LaneNetworkController(LaneStore store) {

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

}
