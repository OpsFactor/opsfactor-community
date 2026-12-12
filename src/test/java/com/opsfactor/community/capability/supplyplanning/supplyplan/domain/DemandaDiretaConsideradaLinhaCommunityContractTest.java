package com.opsfactor.community.capability.supplyplanning.supplyplan.domain;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Produto;
import com.opsfactor.community.capability.supplyplanning.configuration.domain.PerfilExecucaoSupplyPlan.ModeloMajoracaoDemandaDireta;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

/**
 * Contrato Community das linhas de demanda direta consideradas pelo Supply Plan.
 *
 * <p>O runtime aberto usa apenas o Demand Plan como fonte de demanda direta;
 * carteira/customer orders e valores economicos ficam preservados no schema
 * para compatibilidade com o overlay Enterprise. As quantidades fisicas,
 * entretanto, alimentam estoque projetado, safety stock e fair share tanto no
 * heuristico Community quanto no otimizador Enterprise. O Demand Plan
 * original preserva ajustes negativos. As quantidades físicas consideradas
 * no Supply Plan são não negativas e valores não finitos devem falhar.</p>
 */
class DemandaDiretaConsideradaLinhaCommunityContractTest {

    @Test
    void directDemandQuantitiesShouldTreatNullAsOperationalZero() {

        DemandaDiretaConsideradaLinha demandaDiretaConsideradaLinha =
                criaDemandaDiretaConsideradaLinha();

        Assertions.assertEquals(
                0.0d,
                demandaDiretaConsideradaLinha.getQuantidadePlanoDemandaOriginal());
        Assertions.assertEquals(
                0.0d,
                demandaDiretaConsideradaLinha.getQuantidadeDemandaDiretaPlanoDemandaIrrestrita());
        Assertions.assertEquals(
                0.0d,
                demandaDiretaConsideradaLinha.getQuantidadeDemandaDiretaEstoqueSeguranca());

    }

    @Test
    void originalForecastShouldKeepNegativeQuantitiesWithZeroEffectiveDemand() {

        DemandaDiretaConsideradaLinha linha = criaDemandaDiretaConsideradaLinha();
        linha.setQuantidadePlanoDemandaOriginal(-1.0d);
        linha.setQuantidadePlanoDemandaOriginalPropagadaLocationInterna(-2.0d);

        linha.atualizaPlanoIrrestritoCommunityComPlanoDemanda();

        Assertions.assertEquals(-1.0d, linha.getQuantidadePlanoDemandaOriginal());
        Assertions.assertEquals(-2.0d, linha.getQuantidadePlanoDemandaOriginalPropagadaLocationInterna());
        Assertions.assertEquals(0.0d, linha.getQuantidadeDemandaDiretaPlanoDemandaIrrestrita());

        linha.atualizaPlanoIrrestritoComQuantidadesOriginaisEMajoracaoPerfilExecucao(
                ModeloMajoracaoDemandaDireta.SOMENTE_FORECAST,
                ModeloMajoracaoDemandaDireta.SOMENTE_FORECAST,
                null,
                null);

        Assertions.assertEquals(0.0d, linha.getQuantidadeDemandaDiretaPlanoDemandaIrrestrita());
        Assertions.assertEquals(0.0d, linha.getQuantidadeDemandaDiretaEstoqueSeguranca());
        Assertions.assertEquals(0.0d, linha.getQuantidadeDemandaDiretaRestrita());
        Assertions.assertEquals(-1.0d, linha.getQuantidadePlanoDemandaOriginal());
        Assertions.assertEquals(-2.0d, linha.getQuantidadePlanoDemandaOriginalPropagadaLocationInterna());

    }

    @Test
    void originalForecastShouldCombineSignedComponentsBeforeLimitingEffectiveVolume() {

        DemandaDiretaConsideradaLinha linha = criaDemandaDiretaConsideradaLinha();
        linha.setQuantidadePlanoDemandaOriginal(5.0d);
        linha.setQuantidadePlanoDemandaOriginalPropagadaLocationInterna(-2.0d);
        linha.setQuantidadeCarteiraOriginal(4.0d);

        linha.atualizaPlanoIrrestritoComQuantidadesOriginaisEMajoracaoPerfilExecucao(
                ModeloMajoracaoDemandaDireta.PLANO_DEMANDA_MAIS_CARTEIRA,
                ModeloMajoracaoDemandaDireta.PLANO_DEMANDA_MAIS_CARTEIRA,
                null,
                null);

        Assertions.assertEquals(3.0d, linha.getQuantidadeDemandaDiretaPlanoDemandaIrrestrita());
        Assertions.assertEquals(4.0d, linha.getQuantidadeDemandaDiretaCarteiraIrrestrita());
        Assertions.assertEquals(7.0d, linha.getQuantidadeDemandaDiretaEstoqueSeguranca());

    }

    @Test
    void forecastAndOrdersShouldGenerateNoPhysicalOrEconomicDemandWhenNetQuantityIsZero() {

        DemandaDiretaConsideradaLinha linha = criaDemandaDiretaConsideradaLinha();
        linha.setQuantidadePlanoDemandaOriginal(-1.0d);
        linha.setGrossSalesPlanoDemandaOriginal(-10.0d);
        linha.setCustoImpostosPlanoDemandaOriginal(-3.0d);
        linha.setCustoFretePlanoDemandaOriginal(-2.0d);
        linha.setQuantidadeCarteiraOriginal(1.0d);
        linha.setGrossSalesCarteiraOriginal(10.0d);
        linha.setCustoImpostosCarteiraOriginal(3.0d);
        linha.setCustoFreteCarteiraOriginal(2.0d);

        linha.atualizaPlanoIrrestritoComQuantidadesOriginaisEMajoracaoPerfilExecucao(
                ModeloMajoracaoDemandaDireta.PLANO_DEMANDA_MAIS_CARTEIRA,
                ModeloMajoracaoDemandaDireta.PLANO_DEMANDA_MAIS_CARTEIRA,
                null,
                null);

        Assertions.assertEquals(0.0d, linha.getQuantidadeDemandaDiretaIrrestrita());
        Assertions.assertEquals(0.0d, linha.getQuantidadeDemandaDiretaEstoqueSeguranca());
        Assertions.assertEquals(0.0d, linha.getGrossSalesDemandaDiretaIrrestrita());
        Assertions.assertEquals(0.0d, linha.getCustoImpostosDemandaDiretaIrrestrita());
        Assertions.assertEquals(0.0d, linha.getCustoFreteDemandaDiretaIrrestrita());
        Assertions.assertEquals(-1.0d, linha.getQuantidadePlanoDemandaOriginal());
        Assertions.assertEquals(-10.0d, linha.getGrossSalesPlanoDemandaOriginal());
        Assertions.assertEquals(1.0d, linha.getQuantidadeCarteiraOriginal());
        Assertions.assertEquals(10.0d, linha.getGrossSalesCarteiraOriginal());

    }

    @Test
    void negativeForecastShouldReduceEffectiveOrderQuantityAndValuesProportionally() {

        DemandaDiretaConsideradaLinha linha = criaDemandaDiretaConsideradaLinha();
        linha.setQuantidadePlanoDemandaOriginal(2.0d);
        linha.setQuantidadePlanoDemandaOriginalPropagadaLocationInterna(-3.0d);
        linha.setGrossSalesPlanoDemandaOriginalPropagadaLocationInterna(-10.0d);
        linha.setQuantidadeCarteiraOriginal(4.0d);
        linha.setGrossSalesCarteiraOriginal(40.0d);
        linha.setCustoImpostosCarteiraOriginal(12.0d);
        linha.setCustoFreteCarteiraOriginal(8.0d);

        linha.atualizaPlanoIrrestritoComQuantidadesOriginaisEMajoracaoPerfilExecucao(
                ModeloMajoracaoDemandaDireta.PLANO_DEMANDA_MAIS_CARTEIRA,
                ModeloMajoracaoDemandaDireta.PLANO_DEMANDA_MAIS_CARTEIRA,
                null,
                null);

        Assertions.assertEquals(0.0d, linha.getQuantidadeDemandaDiretaPlanoDemandaIrrestrita());
        Assertions.assertEquals(0.0d, linha.getGrossSalesDemandaDiretaPlanoDemandaIrrestrita());
        Assertions.assertEquals(3.0d, linha.getQuantidadeDemandaDiretaCarteiraIrrestrita());
        Assertions.assertEquals(3.0d, linha.getQuantidadeDemandaDiretaEstoqueSeguranca());
        Assertions.assertEquals(30.0d, linha.getGrossSalesDemandaDiretaCarteiraIrrestrita());
        Assertions.assertEquals(9.0d, linha.getCustoImpostosDemandaDiretaCarteiraIrrestrita());
        Assertions.assertEquals(6.0d, linha.getCustoFreteDemandaDiretaCarteiraIrrestrita());
        Assertions.assertEquals(40.0d, linha.getGrossSalesCarteiraOriginal());
        Assertions.assertEquals(12.0d, linha.getCustoImpostosCarteiraOriginal());
        Assertions.assertEquals(8.0d, linha.getCustoFreteCarteiraOriginal());

    }

    @Test
    void originalForecastShouldRejectNonFiniteValuesAndOrderQuantitiesShouldRejectNegatives() {

        DemandaDiretaConsideradaLinha linha = criaDemandaDiretaConsideradaLinha();
        linha.setQuantidadePlanoDemandaOriginal(Double.NaN);
        linha.setQuantidadePlanoDemandaOriginalPropagadaLocationInterna(Double.NEGATIVE_INFINITY);
        linha.setQuantidadeCarteiraOriginal(-1.0d);

        IllegalStateException originalInvalida = Assertions.assertThrows(
                IllegalStateException.class,
                linha::getQuantidadePlanoDemandaOriginal);
        Assertions.assertEquals(
                "Direct demand quantity original demand plan must be finite for "
                        + "material MAT / location PLANT / reference date 2026-01-01T00:00: NaN.",
                originalInvalida.getMessage());
        Assertions.assertThrows(IllegalStateException.class, linha::getQuantidadePlanoDemandaOriginalPropagadaLocationInterna);
        Assertions.assertThrows(IllegalStateException.class, linha::getQuantidadeCarteiraOriginal);

    }

    @Test
    void effectiveDirectDemandQuantitiesShouldRejectNonFiniteRegisteredValues() {

        DemandaDiretaConsideradaLinha demandaDiretaConsideradaLinha =
                criaDemandaDiretaConsideradaLinha();
        demandaDiretaConsideradaLinha.setQuantidadeDemandaDiretaPlanoDemandaRestrita(Double.POSITIVE_INFINITY);

        IllegalStateException illegalStateException =
                Assertions.assertThrows(
                        IllegalStateException.class,
                        demandaDiretaConsideradaLinha::getQuantidadeDemandaDiretaPlanoDemandaRestrita);

        Assertions.assertEquals(
                "Direct demand quantity restricted demand plan direct demand must be finite and non-negative for "
                        + "material MAT / location PLANT / reference date 2026-01-01T00:00: Infinity.",
                illegalStateException.getMessage());

    }

    @Test
    void communityUnconstrainedDemandShouldIncludeDemandPropagatedFromClients() {

        DemandaDiretaConsideradaLinha demandaDiretaConsideradaLinha =
                criaDemandaDiretaConsideradaLinha();
        demandaDiretaConsideradaLinha.setQuantidadePlanoDemandaOriginal(20.0d);
        demandaDiretaConsideradaLinha
                .setQuantidadePlanoDemandaOriginalPropagadaLocationInterna(120.0d);
        demandaDiretaConsideradaLinha.setQuantidadeCarteiraOriginal(15.0d);

        demandaDiretaConsideradaLinha.atualizaPlanoIrrestritoCommunityComPlanoDemanda();

        Assertions.assertEquals(
                140.0d,
                demandaDiretaConsideradaLinha.getQuantidadeDemandaDiretaPlanoDemandaIrrestrita());
        Assertions.assertEquals(
                0.0d,
                demandaDiretaConsideradaLinha.getQuantidadeDemandaDiretaCarteiraIrrestrita());

    }

    private static DemandaDiretaConsideradaLinha criaDemandaDiretaConsideradaLinha() {

        DemandaDiretaConsideradaLinha.DemandaDiretaConsideradaLinhaCompositeKey demandaDiretaConsideradaLinhaCompositeKey =
                new DemandaDiretaConsideradaLinha.DemandaDiretaConsideradaLinhaCompositeKey(
                        new SupplyPlan(),
                        new Location("PLANT"),
                        new Produto("MAT"),
                        LocalDateTime.of(2026, 1, 1, 0, 0));

        return new DemandaDiretaConsideradaLinha(demandaDiretaConsideradaLinhaCompositeKey);

    }

}
