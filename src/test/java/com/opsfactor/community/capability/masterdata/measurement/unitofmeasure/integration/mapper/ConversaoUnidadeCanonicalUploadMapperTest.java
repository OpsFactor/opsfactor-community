package com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.integration.mapper;

import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.integration.dto.ConversaoUnidadeIntegrationDataDto;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.integration.dto.ConversaoUnidadeProdutoIntegrationDataDto;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasureConversion;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.MaterialUnitOfMeasureConversion;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasureConversionLegacyRatioState;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.integration.dto.ConversaoUnidadeIntegrationDataDto.ConversaoUnidadePrimaryKeyIntegrationDTO;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Garante que os contratos Community de upload gravam exclusivamente o par
 * canonico de quantidades e nao preservam a coluna direta depreciada.
 */
class ConversaoUnidadeCanonicalUploadMapperTest {

    @Test
    void globalUploadShouldAllowConversionBetweenAnyRegisteredUnits() {

        UnitOfMeasure unidadeMedidaOrigem = new UnitOfMeasure("ML");
        UnitOfMeasure unidadeMedidaDestino = new UnitOfMeasure("G");
        ConversaoUnidadeIntegrationMapper conversaoUnidadeIntegrationMapper =
                new ConversaoUnidadeIntegrationMapper();

        UnitOfMeasureConversion conversaoUnidade = conversaoUnidadeIntegrationMapper
                .createNewEntityWithPrimaryKeyFromPrimaryKeyDTO(
                        new ConversaoUnidadePrimaryKeyIntegrationDTO("ML", "G"),
                        ConversaoUnidadeIntegrationSupportData.builder()
                                .uomPorId(java.util.Map.of(
                                        "ML", unidadeMedidaOrigem,
                                        "G", unidadeMedidaDestino))
                                .build());

        Assertions.assertSame(unidadeMedidaOrigem, conversaoUnidade.getUnidadeMedidaOrigem());
        Assertions.assertSame(unidadeMedidaDestino, conversaoUnidade.getUnidadeMedidaDestino());

    }

    @Test
    void globalCanonicalUploadShouldClearDeprecatedDirectRatio() {

        UnitOfMeasureConversion conversaoUnidade = new UnitOfMeasureConversion(
                new UnitOfMeasureConversion.ConversaoUnidadeCompositeKey(
                        new UnitOfMeasure("KG"),
                        new UnitOfMeasure("UN")));
        conversaoUnidade.setQuantidadeUnidadeDestinoPorUnidadeOrigem(2.0);

        new ConversaoUnidadeIntegrationMapper().updateEntityNonPrimaryFieldsFromDTO(
                conversaoUnidade,
                ConversaoUnidadeIntegrationDataDto.builder()
                        .originQuantity(4.0)
                        .targetQuantity(10.0)
                        .build(),
                null,
                null);

        Assertions.assertNull(conversaoUnidade.getQuantidadeUnidadeDestinoPorUnidadeOrigemCadastrado());
        Assertions.assertEquals(4.0, conversaoUnidade.getQuantidadeUnidadeOrigemCadastrado());
        Assertions.assertEquals(10.0, conversaoUnidade.getQuantidadeUnidadeDestinoCadastrado());
        Assertions.assertEquals(
                UnitOfMeasureConversionLegacyRatioState.CANONICAL_ONLY,
                conversaoUnidade.getLegacyRatioState());

    }

    @Test
    void materialCanonicalUploadShouldClearDeprecatedDirectRatio() {

        MaterialUnitOfMeasureConversion conversaoUnidadeProduto = new MaterialUnitOfMeasureConversion(
                new MaterialUnitOfMeasureConversion.ConversaoUnidadeProdutoCompositeKey(
                        new Material("MAT-1"),
                        new UnitOfMeasure("KG"),
                        new UnitOfMeasure("UN")));
        conversaoUnidadeProduto.setQuantidadeUnidadeDestinoPorUnidadeOrigem(2.0);

        new ConversaoUnidadeProdutoIntegrationMapper().updateEntityNonPrimaryFieldsFromDTO(
                conversaoUnidadeProduto,
                ConversaoUnidadeProdutoIntegrationDataDto.builder()
                        .originQuantity(4.0)
                        .targetQuantity(10.0)
                        .build(),
                null,
                null);

        Assertions.assertEquals(4.0, conversaoUnidadeProduto.getQuantidadeUnidadeOrigemCadastrado());
        Assertions.assertEquals(10.0, conversaoUnidadeProduto.getQuantidadeUnidadeDestinoCadastrado());
        Assertions.assertEquals(
                UnitOfMeasureConversionLegacyRatioState.CANONICAL_ONLY,
                conversaoUnidadeProduto.getLegacyRatioState());

    }

}
