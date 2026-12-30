package com.opsfactor.community.capability.masterdata.network.location.repository;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import java.util.Collection;

/** Additional constraints on reclassification from capabilities using location roles. */
public interface LocationRoleValidator {

    void validateTransportRoles(Collection<Location> locations);

}
