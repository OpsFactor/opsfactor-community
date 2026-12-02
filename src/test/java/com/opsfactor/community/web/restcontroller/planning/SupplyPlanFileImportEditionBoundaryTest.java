package com.opsfactor.community.web.restcontroller.planning;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/** Community must not publish the Enterprise-only file-import endpoint. */
class SupplyPlanFileImportEditionBoundaryTest {

    @Test
    void communityContextDoesNotRegisterTheImportController() {

        new ApplicationContextRunner()
                .withUserConfiguration(SupplyPlanFileImportController.class)
                .run(context -> assertThat(context).doesNotHaveBean(SupplyPlanFileImportController.class));

    }

}
