package com.opsfactor.community.capability.demandplanning.configuration.domain;

import com.opsfactor.community.capability.configuration.domain.cluster.ClusteringProfile;

import com.opsfactor.community.capability.configuration.domain.GlobalParameters;
import com.opsfactor.community.capability.masterdata.calendar.profile.domain.SimpleCalendarProfile;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.platform.calendar.CalendarioSimples;
import com.opsfactor.community.platform.utility.Constantes;
import lombok.*;

import jakarta.annotation.Nullable;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Data
// lombok: @ToString, @EqualsAndHashCode, @Getter on all fields @Setter on all non-final fields, and @RequiredArgsConstructor
@EqualsAndHashCode(of="id")
@ToString(of="id")
@NoArgsConstructor
@AllArgsConstructor
@RequiredArgsConstructor
@Entity
public class DemandPlanningExecutionProfile {

    /** Versão da classificação usada nesta configuração; LEGADO é somente a compatibilidade explícita. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "perfil_clusterizacao_id", nullable = false)
    private ClusteringProfile perfilClusterizacao = ClusteringProfile.referenciaLegada();


    @Id
    @Column(length = 50)
    @NonNull
    private String id;

    private String descricao;

    /** Perfis anteriores à colaboração permanecem inativos até adesão explícita. */
    private Boolean executarPlanejamentoColaborativo;
    private Boolean gerarColaboracaoSellout;
    private Boolean projetarSellinComEstoque;
    private String versaoMalhaSelloutId;

    /** Sem perfil, a reposição usa oferta ilimitada. Com perfil, a colaboração usa expedições restritas. */
    private String perfilSupplySelloutId;

    /**
     * Escopo da colaboração. Cada chave identifica um cliente final. Apenas valores
     * true usam o saldo inicial quando a conversão está ativa. A coluna JSON guarda
     * a seleção junto ao perfil, sem lazy loading durante jobs ou consultas em lote.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Boolean> locationsColaboracaoSellout;

    /** Uma configuração antiga sem seleção equivale a nenhum participante. */
    public Map<String, Boolean> getLocationsColaboracaoSellout() {

        return locationsColaboracaoSellout == null ? Map.of() : locationsColaboracaoSellout;

    }

    /** Política Enterprise de eventos. Valores ausentes preservam o comportamento dos perfis anteriores. */
    @Enumerated(EnumType.STRING)
    private Constantes.DPModeloUplift defaultEventUpliftModel;

    /** Receita reutilizável. Demand Planning aceita somente bucket homogêneo nas duas edições. */
    @ManyToOne(fetch = FetchType.LAZY)
    private SimpleCalendarProfile perfilCalendario;

    /** Coluna de transição: consumida apenas enquanto o cadastro antigo não foi vinculado. */
    private Constantes.TamanhoBucket tamanhoBucket;

    @Getter(AccessLevel.NONE)
    @Enumerated(EnumType.ORDINAL)
    private Constantes.TipoDocumentoVenda tipoDocumentoVenda;

    /**
     * Ignora vínculos circulares de sucessão no cálculo de demanda.
     * Null representa true para perfis novos e bases anteriores ao parâmetro.
     * No modelo compartilhado, a configuração é consumida apenas pelo Enterprise.
     */
    private Boolean ignorarSucessoesProdutoCirculares;

    private Boolean restringePeriodosEdicaoPlano;
    private @Nullable Integer periodoInicialEdicaoPlano;
    private @Nullable Integer periodoFinalEdicaoPlano;

    /*
     * Horizonte operacional do Demand Plan em periodos.
     *
     * Null preserva o default historico de um periodo. Valor explicitamente
     * cadastrado precisa ser positivo: services/front bloqueiam payloads novos,
     * mas o dominio tambem protege snapshots antigos, cargas diretas e
     * consumidores Enterprise que consultam a entidade sem passar pela borda
     * REST Community.
     */
    private Integer numeroPeriodosHorizontePlanejamento;

    @ManyToOne
    private UnitOfMeasure unidadeMedidaPadraoDP;

    /*
     * IDs Enterprise dos niveis de agregacao usados para MAPE/HTS.
     *
     * A entidade de perfil e compartilhada entre Community e Enterprise. Por
     * isso os campos ficam aqui como ponte de schema, mas o Community bloqueia
     * qualquer escrita/leitura funcional desses valores no service de borda e
     * no mapper. O Enterprise valida os ids contra seus repositories privados
     * antes de persistir.
     */
    private String nivelAgregacaoMaterialMapeId;
    private String nivelAgregacaoLocationMapeId;

    @OneToMany(mappedBy = "parametrosDemandPlanNivelClusterCompositeKey.perfilExecucaoDemandPlan", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<DemandPlanClusterParameters> parametrosForecast = new HashSet<>();

    public Constantes.TamanhoBucket getTamanhoBucket() {
        if (perfilCalendario != null) {
            return perfilCalendario.getTamanhoBucketBase();
        }
        return (tamanhoBucket == null) ? Constantes.TamanhoBucket.MENSAL : tamanhoBucket;
    }

    public Constantes.TipoDocumentoVenda getTipoDocumentoVenda(GlobalParameters parametrosGlobais) {
        return (tipoDocumentoVenda == null) ? parametrosGlobais.getTipoDocumentoVenda() : tipoDocumentoVenda;
    }

    /** Default funcional explícito; false preserva a rejeição de circularidades. */
    public boolean getIgnorarSucessoesProdutoCirculares() {

        return !Boolean.FALSE.equals(ignorarSucessoesProdutoCirculares);

    }

    public boolean getRestringePeriodosEdicaoPlano() {
        return (restringePeriodosEdicaoPlano == null) ? false : restringePeriodosEdicaoPlano;
    }

    public int getNumeroPeriodosHorizontePlanejamento() {
        if (perfilCalendario != null) {
            return perfilCalendario.getNumeroPeriodosBucketBase();
        }
        return (numeroPeriodosHorizontePlanejamento == null)
                ? 1
                : getInteiroOperacionalPositivoCadastrado(
                        numeroPeriodosHorizontePlanejamento,
                        "Demand Planning execution profile planning horizon in periods");
    }

    public int getNumeroDiasHorizontePlanejamento(LocalDateTime dataHorarioReferencia) {
        if (perfilCalendario == null && numeroPeriodosHorizontePlanejamento == null) {
            return 1;
        }

        int numeroPeriodosHorizontePlanejamentoCadastrado =
                getInteiroOperacionalPositivoCadastrado(
                        getNumeroPeriodosHorizontePlanejamento(),
                        "Demand Planning execution profile planning horizon in periods");

        return CalendarioSimples.getOffsetPeriodosEntreDataHorarios(
                dataHorarioReferencia,
                CalendarioSimples.getPrimeiraDataHorarioPeriodoCalendarioComOffset(
                        dataHorarioReferencia,
                        numeroPeriodosHorizontePlanejamentoCadastrado,
                        getTamanhoBucket()),
                Constantes.TamanhoBucket.DIARIO);
    }

    /**
     * Valida inteiros operacionais que ja vieram preenchidos no snapshot.
     *
     * <p>Nao recebe default porque esse helper representa apenas o caminho de
     * valor cadastrado. Assim fica explicito, no metodo consumidor, quando
     * `null` e default publico e quando zero/negativo e dado invalido que nao
     * deve ser mascarado por truncamento.</p>
     */
    private static int getInteiroOperacionalPositivoCadastrado(
            Integer valorOperacionalCadastrado,
            String descricaoCampo) {

        if (valorOperacionalCadastrado <= 0) {
            throw new IllegalArgumentException(
                    descricaoCampo
                            + " must be positive when explicitly configured: "
                            + valorOperacionalCadastrado
                            + ".");
        }

        return valorOperacionalCadastrado;
    }

}
