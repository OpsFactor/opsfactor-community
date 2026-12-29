package com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.projection;

import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfileInventoryPolicy;
import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfile;
import com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.domain.InventoryPolicy;
import com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.domain.MaterialLocationInventoryPolicy;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjection;
import com.opsfactor.community.capability.supplyplanning.configuration.repository.PerfilExecucaoPoliticaEstoquesRepository;
import com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.repository.PoliticaEstoquesRepository;
import com.opsfactor.community.platform.calendar.Calendario;
import com.opsfactor.community.platform.utility.FuncoesMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Factory da projection operacional de politica de estoques.
 *
 * <p>No Community a projection alimenta apenas safety stock e parametros
 * operacionais do heuristico. Inventory Policy Optimization e resultados de
 * otimizacao de politica permanecem no overlay Enterprise.</p>
 */
@Component
public class PoliticaEstoquesProjectionFactory {
    
    /**
     * Repositório de associação entre perfil de execução Supply Plan e políticas de estoque.
     *
     * O DRP regular usa a seleção do próprio perfil. A reposição de suporte não possui
     * perfil operacional e usa as políticas vigentes, em ordem de prioridade.
     */
    @Autowired
    private PerfilExecucaoPoliticaEstoquesRepository perfilExecucaoPoliticaEstoquesRepository;
    @Autowired
    private PoliticaEstoquesRepository politicaEstoquesRepository;

    /** Mesma resolução temporal e de prioridade usada no DRP, para cálculos sem perfil próprio. */
    public PoliticaEstoquesProjection getPoliticaEstoquesProjection(
            Calendario calendario, CadastroEParametrosProjection parametros) {

        return getPoliticaEstoquesProjection(calendario, parametros,
                politicaEstoquesRepository.customFindAllWithMaterialLocation().stream()
                        .sorted(Comparator.comparing(InventoryPolicy::getPrioridade))
                        .toList());

    }
    
    public PoliticaEstoquesProjection getPoliticaEstoquesProjection(
            Calendario calendario,
            CadastroEParametrosProjection cadastroEParametrosProjection,
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan) {

        List<InventoryPolicy> politicasEstoquesOrdenadasPorPrioridade =
                perfilExecucaoPoliticaEstoquesRepository
                        .customFindByPerfilExecucaoSupplyPlan(perfilExecucaoSupplyPlan.getId())
                        .stream()
                        .map(SupplyPlanExecutionProfileInventoryPolicy::getPoliticaEstoques)
                        .sorted(Comparator.comparing(InventoryPolicy::getPrioridade))
                        .collect(Collectors.toList());

        return getPoliticaEstoquesProjection(
                calendario,
                cadastroEParametrosProjection,
                politicasEstoquesOrdenadasPorPrioridade);

    }

    private PoliticaEstoquesProjection getPoliticaEstoquesProjection(
            Calendario calendario,
            CadastroEParametrosProjection cadastroEParametrosProjection,
            Collection<InventoryPolicy> politicasEstoquesOrdenadasPorPrioridade) {

        PoliticaEstoquesProjection politicaEstoquesProjection = new PoliticaEstoquesProjection();
        politicaEstoquesProjection.calendario = calendario;
        politicaEstoquesProjection.cadastroEParametrosProjection = cadastroEParametrosProjection;

        for (InventoryPolicy politicaEstoques : politicasEstoquesOrdenadasPorPrioridade) {

            int posicaoPeriodoInicio = (politicaEstoques.getDataHorarioInicio() == null) ? 0 : Math.max(0, calendario.getPosicaoPeriodo(politicaEstoques.getDataHorarioInicio()));
            int posicaoPeriodoFim = (politicaEstoques.getDataHorarioFim()== null) ? calendario.getNumeroPeriodosTotais()-1 : Math.min(calendario.getPosicaoPeriodoFinalFuturo(), calendario.getPosicaoPeriodo(politicaEstoques.getDataHorarioFim()));

            for (int i = posicaoPeriodoInicio; i <= posicaoPeriodoFim; i++) {

                for (MaterialLocationInventoryPolicy politicaEstoquesMaterialLocation : politicaEstoques.getPoliticaEstoquesMaterialLocationList()) {

                    Material material = politicaEstoquesMaterialLocation.getMaterial();
                    Location location = politicaEstoquesMaterialLocation.getLocation();

                    FuncoesMap.getOrAddElementoDeNestedMap(
                            politicaEstoquesProjection.mapaPoliticaEstoquesVigenteParaPeridoLocationMaterial,
                            MaterialLocationInventoryPolicy.class,
                            () -> politicaEstoquesMaterialLocation,
                            i, location, material);

                }
            }
        }

        return politicaEstoquesProjection;

    }
    
}
