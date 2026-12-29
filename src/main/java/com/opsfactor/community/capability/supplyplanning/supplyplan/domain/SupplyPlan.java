package com.opsfactor.community.capability.supplyplanning.supplyplan.domain;

import com.opsfactor.community.capability.configuration.domain.GlobalParameters;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.calendar.SupplyPlanCalendarProfile;
import com.opsfactor.community.capability.supplyplanning.distributionplan.domain.DistributionPlanItem;
import com.opsfactor.community.capability.supplyplanning.inventoryplan.domain.InventoryPlanItem;
import com.opsfactor.community.capability.supplyplanning.productionplan.domain.ProductionPlanItem;
import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfile;
import com.opsfactor.community.capability.supplyplanning.configuration.domain.optimizer.presetconstraint.PresetConstraintGroup;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.SupplyNetworkVersion;
import com.opsfactor.community.capability.demandplanning.demandplan.domain.DemandPlan;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjection;
import com.opsfactor.community.platform.calendar.CalendarioSimples;
import com.opsfactor.community.platform.calendar.Calendario;
import com.opsfactor.community.platform.utility.Constantes;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.opsfactor.community.capability.demandplanning.demandplan.projection.DemandPlanningProjection;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * Supply Plan Community executado pelo motor heuristico.
 *
 * <p>O plano guarda linhas de distribuicao, producao, estoque e demanda direta
 * considerada. A associação de preset constraint é compartilhada para manter
 * a tabela única; suas regras, setup plan, process chains e resultados de
 * otimização pertencem ao Enterprise.</p>
 */
@Data // lombok: @ToString, @EqualsAndHashCode, @Getter on all fields @Setter on all non-final fields, and @RequiredArgsConstructor
@EqualsAndHashCode(of="id")
@ToString(onlyExplicitlyIncluded = true)
@NoArgsConstructor
@Entity
public class SupplyPlan implements Comparable<SupplyPlan> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @ToString.Include
    private Long id;

    @ToString.Include
    private String descricao;
    
    private LocalDateTime horarioGeracao;
    
    String usuarioGeradorPlano;

    /** Imported plans retain their original horizon. */
    @Column(name = "imported_from_files")
    private Boolean importedFromFiles;

    /** Identifica o cálculo auxiliar de reposição. Planos operacionais anteriores continuam com null. */
    @Column(name = "sellout_support")
    private Boolean selloutSupport;

    /**
     * Entrada exclusiva da rodada em curso, compartilhada entre as etapas da cadeia.
     * A fotografia persistida é a demanda direta considerada, nunca esta referência.
     */
    @Transient
    @JsonIgnore
    private transient DemandPlanningProjection demandaSellout;

    public boolean isImportedFromFiles() {
        return Boolean.TRUE.equals(importedFromFiles);
    }
    
    /**
     * Guarda referência ao plano de suporte usado para se projetar o estoque inicial deste plano
     * Long para não depender de outros registros da tabela de supply plan (permitindo exclusão)
     */
    Long supplyPlanIdParaProjecaoEstoqueInicial;

    /** Null for historical or imported results that do not carry physical shipment provenance. */
    private Boolean shipmentSnapshotAvailable;

    /** representa o período a partir do qual o plano será gerado */
    @ToString.Include
    private LocalDateTime dataInicioPlano;
    private LocalDateTime dataFimPlano; // calculada no momento da geração do plano
    
    @ToString.Include
    @Enumerated(EnumType.ORDINAL)
    private Constantes.TamanhoBucket tamanhoBucket;

    /** Demand Plan de referência para a geração deste distribution plan */
    @ManyToOne
    private DemandPlan demandPlan;
    
    @ManyToOne
    private SupplyNetworkVersion versaoMalha;
    
    /** Supply plan em nível mais agregado que serve de referência para a cobertura target de estoques */
    @ManyToOne
    private SupplyPlan supplyPlanReferencia;
    
    @ManyToOne
    private SupplyPlanExecutionProfile perfilExecucaoSupplyPlan;

    /** Cópia da receita usada na primeira execução; nunca é renovada ao reexecutar. */
    @OneToOne(mappedBy = "supplyPlan", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private SupplyPlanCalendarProfile perfilCalendarioSupplyPlan;

    /**
     * Grupo compartilhado associado ao plano para preset constraints.
     *
     * <p>A associação é propositalmente unidirecional e lazy: o Community não
     * navega para as regras Enterprise, enquanto o Enterprise pode resolver o
     * grupo a partir de um plano sem tabela ou vínculo transitório paralelo.</p>
     */
    @ManyToOne(fetch = FetchType.LAZY)
    private PresetConstraintGroup presetConstraintGroup;

    @OneToMany(mappedBy = "key.supplyPlan", orphanRemoval = true)
    private Set<DistributionPlanItem> linhasDistributionPlan = new HashSet<>();
    
    @OneToMany(mappedBy = "productionPlanLinhaCompositeKey.supplyPlan", orphanRemoval = true)
    private Set<ProductionPlanItem> linhasProductionPlan = new HashSet<>();
    
    @OneToMany(mappedBy = "inventoryPlanLinhaCompositeKey.supplyPlan", orphanRemoval = true)
    private Set<InventoryPlanItem> linhasInventoryPlan = new HashSet<>();

    @OneToMany(mappedBy = "demandaDiretaConsideradaLinhaCompositeKey.supplyPlan", orphanRemoval = true)
    private Set<ConsideredDirectDemandItem> linhasDemandaDiretaConsiderada = new HashSet<>();

    public enum TipoLinhaSupplyPlan {
        PRODUCTION, DISTRIBUTION, INVENTORY
    }
    
    public void addDistributionPlanItem(DistributionPlanItem distributionPlanItem) {
        linhasDistributionPlan.add(distributionPlanItem);
    }
    
    public void addProductionPlanLinha(ProductionPlanItem productionPlanLinha) {
        linhasProductionPlan.add(productionPlanLinha);
    }
    
    public LocalDateTime getHorarioGeracao() {
        return (horarioGeracao == null) ? LocalDateTime.MAX : horarioGeracao;
    }
    
    public SupplyPlanExecutionProfile getPerfilExecucaoSupplyPlan() {
        return (perfilExecucaoSupplyPlan == null) ? new SupplyPlanExecutionProfile() : perfilExecucaoSupplyPlan;
    }

    /**
     * Retorna exatamente o perfil persistido, sem o fallback historico do getter
     * publico.
     *
     * <p>O fallback de {@link #getPerfilExecucaoSupplyPlan()} preserva
     * compatibilidade com calculos antigos que tratavam perfil ausente como
     * perfil default. Em validacoes de snapshot salvo, porem, esse fallback
     * esconderia uma quebra real de persistencia. Services que precisam provar
     * que o Supply Plan esta completo devem usar este metodo.</p>
     */
    public SupplyPlanExecutionProfile getPerfilExecucaoSupplyPlanCadastrado() {

        return perfilExecucaoSupplyPlan;

    }

    /**
     * Traz calendário com períodos futuros (incluindo período presente) do supply plan
     * @return
     */
    public Calendario getCalendarioDoSupplyPlan(GlobalParameters parametrosGlobais) {

        // A receita pertence à execução. Nunca reconstruir resultados históricos
        // usando o perfil mestre, que pode ter sido alterado depois da execução.
        if (getPerfilCalendarioSupplyPlan() != null) {
            return getPerfilCalendarioSupplyPlan().criarCalendario(getDataInicioPlano());
        }
        
        Constantes.TamanhoBucket tamanhoBucketConsiderado = (getTamanhoBucket() == null) ? Constantes.TamanhoBucket.MENSAL : getTamanhoBucket();
        LocalDateTime dataInicial = (getDataInicioPlano() == null) ? CalendarioSimples.getPrimeiraDataHorarioPeriodo(LocalDateTime.now(), tamanhoBucketConsiderado) : getDataInicioPlano();
        // data final não-efetiva : deveria ser a última data do último período
        // no entanto, como se exporta o calendário e não a data este deixa de ser um problema
        LocalDateTime dataFinal = (getDataFimPlano() == null) ?
                dataInicial.plusDays(getPerfilExecucaoSupplyPlan().getHorizontePlanoDiasMaximo(parametrosGlobais) - 1) 
                : getDataFimPlano();
        
        CalendarioSimples calendario = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(tamanhoBucketConsiderado, dataInicial, dataFinal);
        
        return calendario;
        
    }
    
    public Calendario getCalendarioDoSupplyPlanComPeriodoPassadoParaEstoqueInicial(GlobalParameters parametrosGlobais) {

        return getCalendarioDoSupplyPlan(parametrosGlobais).comPeriodoPassado();
                
    }

    public Calendario getCalendarioDoSupplyPlanParaLocationComPeriodoPassadoParaEstoqueInicial(CadastroEParametrosProjection cadastroEParametrosProjection, Location location) {

        if (isImportedFromFiles() || getPerfilCalendarioSupplyPlan() != null) {
            return getCalendarioDoSupplyPlanParaLocation(cadastroEParametrosProjection, location).comPeriodoPassado();
        }

        Constantes.TamanhoBucket tamanhoBucketConsiderado = (getTamanhoBucket() == null) ? Constantes.TamanhoBucket.MENSAL : getTamanhoBucket();
        LocalDateTime dataInicial = (getDataInicioPlano() == null) ? CalendarioSimples.getPrimeiraDataHorarioPeriodo(LocalDateTime.now(), tamanhoBucketConsiderado) : getDataInicioPlano();
        // data final não-efetiva : deveria ser a última data do último período
        // no entanto, como se exporta o calendário e não a data este deixa de ser um problema
        LocalDateTime dataFinal = (getDataFimPlano() == null) ?
                dataInicial.plusDays(getPerfilExecucaoSupplyPlan().getHorizontePlanoDias(cadastroEParametrosProjection, location) - 1)
                : getDataFimPlano();

        return CalendarioSimples.criaCalendarioDeDatas(
                tamanhoBucketConsiderado,
                dataInicial.minusSeconds(1), // para acomodar período do estoque inicial
                dataInicial,
                dataFinal);

    }

    /**
     * Mesmo que o método getCalendarioDoSupplyPlan(parametrosGlobais), mas traz horizonte específico da location
     * @return
     */
    public Calendario getCalendarioDoSupplyPlanParaLocation(CadastroEParametrosProjection cadastroEParametrosProjection, Location location) {

        if (isImportedFromFiles() || (Boolean.TRUE.equals(selloutSupport) && perfilExecucaoSupplyPlan == null)) {
            return getCalendarioDoSupplyPlan(cadastroEParametrosProjection.getParametrosGlobais());
        }

        if (getPerfilCalendarioSupplyPlan() != null) {
            Calendario calendario = getCalendarioDoSupplyPlan(cadastroEParametrosProjection.getParametrosGlobais());
            int ultimaPosicao = getPerfilExecucaoSupplyPlan().getUltimoPeriodoFuturoHorizonteAPartirPeriodoPresente(
                    location, calendario, cadastroEParametrosProjection);
            return calendario.comHorizonteFuturo(ultimaPosicao - calendario.getPosicaoPeriodoPresente() + 1);
        }
        
        Constantes.TamanhoBucket tamanhoBucketConsiderado = (getTamanhoBucket() == null) ? Constantes.TamanhoBucket.MENSAL : getTamanhoBucket();
        LocalDateTime dataInicial = (getDataInicioPlano() == null) ? CalendarioSimples.getPrimeiraDataHorarioPeriodo(LocalDateTime.now(), tamanhoBucketConsiderado) : getDataInicioPlano();
        // data final não-efetiva : deveria ser a última data do último período
        // no entanto, como se exporta o calendário e não a data este deixa de ser um problema
        LocalDateTime dataFinal = (getDataFimPlano() == null) ? 
                dataInicial.plusDays(getPerfilExecucaoSupplyPlan().getHorizontePlanoDias(cadastroEParametrosProjection, location) - 1) 
                : getDataFimPlano();
        
        CalendarioSimples calendario = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(tamanhoBucketConsiderado, dataInicial, dataFinal);
        
        return calendario;
        
    }

    @Override
    public int compareTo(SupplyPlan supplyPlan) {
        return getId().compareTo(supplyPlan.getId());
    }

}
