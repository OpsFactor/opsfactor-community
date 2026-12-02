package com.opsfactor.community.capability.supplyplanning.supplyplan.fileimport;

import com.opsfactor.community.capability.supplyplanning.distributionplan.domain.DistributionPlanItem;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlan;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Locale;

/** Edition extension for importing the freight detail of a restricted Distribution Plan. */
public interface SupplyPlanFreightFileImport {

    byte[] template();

    byte[] template(Locale locale);

    void importFreight(SupplyPlan plan, List<DistributionPlanItem> distribution, MultipartFile file);

    void importFreight(SupplyPlan plan, List<DistributionPlanItem> distribution, MultipartFile file, Locale locale);

}
