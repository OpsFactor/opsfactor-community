

package com.opsfactor.community.capability.masterdata.network.supplynetwork.domain;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.projection.SupplyNetworkCacheInvalidation.Versioned;
import com.opsfactor.community.capability.configuration.domain.GlobalParameters;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportationLaneMaterial.LinhaTransporteProdutoCompositeKey;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.platform.calendar.Calendario;
import com.opsfactor.community.platform.calendar.CalendarioSimples;
import com.opsfactor.community.platform.utility.Constantes;
import com.opsfactor.community.platform.utility.Constantes.StatusProduto;
import lombok.*;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static java.util.stream.Collectors.groupingBy;

@Data // lombok: @ToString, @EqualsAndHashCode, @Getter on all fields @Setter on all non-final fields, and @RequiredArgsConstructor
@ToString(of="linhaTransporteCompositeKey") // importante para nao gerar dependencia recursiva entre linha transporte produto e linha transporte
@NoArgsConstructor
@RequiredArgsConstructor
@EqualsAndHashCode(of="linhaTransporteCompositeKey")
@Entity
public class TransportationLane implements Serializable, Versioned {

    @EmbeddedId
    @NonNull // null check pelo lombok : também usado para definir campos obrigatórios no construtor lombok
    private LinhaTransporteCompositeKey linhaTransporteCompositeKey;
    
    @Data // lombok: @ToString, @EqualsAndHashCode, @Getter on all fields @Setter on all non-final fields, and @RequiredArgsConstructor
    @NoArgsConstructor
    @AllArgsConstructor
    @Embeddable
    @EqualsAndHashCode
    public static class LinhaTransporteCompositeKey implements Serializable {

        @ManyToOne
        @NonNull // null check pelo lombok : também usado para definir campos obrigatórios no construtor lombok
        private SupplyNetworkVersion versaoMalha;
        
        @ManyToOne
        @NonNull // null check pelo lombok : também usado para definir campos obrigatórios no construtor lombok
        private Location locationOrigem;
        
        @ManyToOne
        @NonNull // null check pelo lombok : também usado para definir campos obrigatórios no construtor lombok
        private Location locationDestino;

    }
    
    /*
     * Lead time fisico da linha em dias. Null preserva ausencia operacional
     * legada e equivale a zero; valor cadastrado precisa ser finito e nao
     * negativo para nao antecipar recebimentos silenciosamente.
     */
    private Double leadTimeDias;

    /** Transshipment locations belong only to the physical path between two planning endpoints. */
    @PrePersist
    @PreUpdate
    public void validateLaneEndpoints() {

        if (getLocationOrigem().getTipoLocation() == Location.TipoLocation.PONTO_TRANSBORDO
                || getLocationDestino().getTipoLocation() == Location.TipoLocation.PONTO_TRANSBORDO) {
            throw new IllegalArgumentException("Transportation Lane " + getLocationOrigem().getId() + " -> "
                    + getLocationDestino().getId() + " cannot start or end at a Transshipment Point. Use a Transportation Leg.");
        }

    }

    /** Runtime view of the shared lane. Never persist a derived cost, availability or duration. */
    @Transient
    @Getter(AccessLevel.NONE)
    private TransportIndex.Plan transportPlan;

    public boolean temRotaAtiva() {

        return transportPlan != null && transportPlan.active() && !transportPlan.routes().isEmpty();

    }

    public Set<String> getGlobalFleetIds() {

        return transportPlan == null ? Set.of() : transportPlan.fleets();

    }

    /** A plain lane retains the original fleet eligibility. */
    public boolean aceitaModal(ModalTransporte modal) {

        return getAtivo() && (!temRotaAtiva() || transportPlan.routes().stream().anyMatch(route -> route.primaryMode() == modal));

    }

    /** Resolve a full trip, preserving an explicit free trip and rejecting partial prices. */
    public OptionalDouble custoAlternativa(ModalTransporte modal, String vehicleTypeId) {

        if (getActiveRoutes().size() != 1) return OptionalDouble.empty();
        return custoAlternativa(getActiveRoutes().getFirst().alternativeNumber(), modal, vehicleTypeId);

    }

    /** Each service is an independent supply decision, including equal-duration alternatives. */
    public List<TransportNetwork.Quote> getActiveRoutes() {

        return transportPlan == null ? List.of() : transportPlan.routes();

    }

    public OptionalDouble custoAlternativa(Integer routeNumber, ModalTransporte modal, String vehicleTypeId) {

        TransportNetwork.Quote base = getActiveRoutes().stream()
                .filter(route -> route.alternativeNumber().equals(routeNumber)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown or inactive route " + routeNumber));
        if (modal != null && base.primaryMode() != modal) {
            throw new IllegalArgumentException("Vehicle mode does not match selected Transportation Lane Route.");
        }
        TransportNetwork.Quote quote = vehicleTypeId == null ? base
                : transportPlan.byVehicle().get(routeNumber).getOrDefault(vehicleTypeId, base);
        if ("INCOMPLETE".equals(quote.costSource())) {
            throw new IllegalStateException(getLocationOrigem().getId() + " -> " + getLocationDestino().getId()
                    + " #" + quote.alternativeNumber() + " " + quote.warning());
        }
        return quote.tripCost() == null ? OptionalDouble.empty() : OptionalDouble.of(quote.tripCost());

    }

    /** An explicit material denial takes precedence over all implicit allow lists. */
    public boolean aceitaMaterial(String material, Boolean registered) {

        if (Boolean.FALSE.equals(registered)) return false;
        boolean original = Boolean.TRUE.equals(registered) || getHabilitadoProdutosNaoCadastradosLinhaTransporte();
        return transportPlan == null ? original : transportPlan.permits(material, registered != null, original);

    }

    public boolean temPoliticaMaterial() {

        return transportPlan != null && transportPlan.policy() != null;

    }



    /*
     * Distancia da rota e reservada ao Enterprise, onde pode alimentar mapa,
     * baricentro, frete e analises geograficas. O Community preserva o campo
     * por compatibilidade de schema, mas suas APIs nao exportam nem persistem
     * valores preenchidos.
     */
    private Double distanciaKm;
    
    /**
     * Prioridade de uso da linha de transporte, onde 0 representa a prioridade máxima
     * Sobrescrito no nível material em LinhaTransporteProduto
     */
    private Integer prioridade;
    
    private Boolean habilitadoProdutosDescontinuados;
    private Boolean habilitadoProdutosNaoLancados;
    private Boolean habilitadoProdutosNaoCadastradosLinhaTransporte;

    /**
     * Unidade de medida para múltiplos e lote mínimo
     */
    @Getter(AccessLevel.NONE)
    @ManyToOne
    private UnitOfMeasure unidadeMedidaLoteMinimoMultiploTransporte;
    /*
     * Null significa ausencia de restricao fisica. Quando o usuario cadastra
     * valor, a linha de transporte deve falhar cedo para negativo ou valor nao
     * finito, antes de a projection transformar esse cadastro em lote/multiplo
     * usado por heuristico e optimizer Enterprise.
     */
    private Double loteMinimoTransporte;

    /*
     * Diferente do lote minimo, multiplo presente precisa ser estritamente
     * positivo: zero nao representa "sem multiplo", pois a propria presenca do
     * OptionalDouble ativa variaveis/restricoes de arredondamento.
     */
    private Double multiploTransporte;
    
    @OneToMany(mappedBy="linhaTransporteProdutoCompositeKey.linhaTransporte", fetch = FetchType.LAZY)
    @MapKeyJoinColumn(name = "produto_id")
    private Map<Material, TransportationLaneMaterial> mapaLinhaTransporteProduto = new HashMap<>();
    
    private Boolean ativo;
        
    public Location getLocationOrigem() {
        return linhaTransporteCompositeKey.locationOrigem;
    }
    
    public void setLocationOrigem(Location location) {
        linhaTransporteCompositeKey.locationOrigem = location;
    }
    
    public Location getLocationDestino() {
        return linhaTransporteCompositeKey.locationDestino;
    }
    
    public void setLocationDestino(Location location) {
        linhaTransporteCompositeKey.locationDestino = location;
    }
    
    /**
     * Confronta habilitadoProdutosDescontinuados, habilitadoProdutosNaoLancados e habilitadoProdutosNaoCadastradosLinhaTransporte
     * com produto e verifica se o material pode ser transportado
     * @param material
     * @param dataReferencia
     * @param parametrosGlobais
     * @return 
     */
    public boolean verificaSeMaterialPodeSerTransferidoNaLinhaTransporte(
            Material material, LocalDateTime dataReferencia, GlobalParameters parametrosGlobais) {
        if (aceitaMaterial(material.getId(), mapaLinhaTransporteProduto.containsKey(material)
                ? mapaLinhaTransporteProduto.get(material).getAtivo() : null)) {
            
            Constantes.StatusProduto statusProduto = material.getStatusProduto(
                    dataReferencia, getLocationDestino(), parametrosGlobais);
            
            if (getHabilitadoProdutosDescontinuados() || !statusProduto.equals(StatusProduto.DESCONTINUADO)) {
                if (getHabilitadoProdutosNaoLancados() || !statusProduto.equals(StatusProduto.NAO_LANCADO)) {
                    return true;
                }
            }
        }
        return false;
    }
    
    /**
     * Método obtém uma linhaTransporteProduto mesmo que não exista no banco de dados
     * Nova linhaTransporteProduto é objeto não persistido e com valores padrão para 
     * todos os parâmetros
     * A nova linhaTransporteProduto não é salva no mapa Map<Produto,LinhaTransporteProduto>
     * 
     * @param produto
     * @return 
     */
    public TransportationLaneMaterial getLinhaTransporteProduto(Material produto) {
        TransportationLaneMaterial linhaTransporteProduto;
        if (!mapaLinhaTransporteProduto.containsKey(produto)) {
            linhaTransporteProduto = new TransportationLaneMaterial();
            linhaTransporteProduto.setLinhaTransporteProdutoCompositeKey(new LinhaTransporteProdutoCompositeKey());
            linhaTransporteProduto.setLinhaTransporte(this);
            linhaTransporteProduto.setProduto(produto);
        } else {
            linhaTransporteProduto = mapaLinhaTransporteProduto.get(produto);
        }
        return linhaTransporteProduto;
    }
    
    public Integer getLeadTimeDiasInteiro() {

        if (transportPlan != null && (temRotaAtiva() || leadTimeDias == null)
                && transportPlan.standard().leadTimeDays() != null) {
            return (int) Math.ceil(transportPlan.standard().leadTimeDays());
        }

        return (int) Math.ceil(getValorLogisticoNaoNegativoOuZero(
                leadTimeDias,
                "lead time days"));

    }

    public Double getLeadTimeDiasCadastrado() {
        return leadTimeDias;
    }
    
    public Boolean getHabilitadoProdutosDescontinuados() {
        return (habilitadoProdutosDescontinuados == null) ? true : habilitadoProdutosDescontinuados;
    }
    
    /**
     * Usado para data upload (retorna o valor real do campo, mesmo que seja nulo)
     * @return 
     */
    public Boolean getHabilitadoProdutosDescontinuadosCadastrado() {
        return habilitadoProdutosDescontinuados;
    }
    
    public Boolean getHabilitadoProdutosNaoLancados() {
        return (habilitadoProdutosNaoLancados == null) ? true : habilitadoProdutosNaoLancados;
    }
    
    /**
     * Usado para data upload (retorna o valor real do campo, mesmo que seja nulo)
     * @return 
     */
    public Boolean getHabilitadoProdutosNaoLancadosCadastrado() {
        return habilitadoProdutosNaoLancados;
    }
    
    public boolean getHabilitadoProdutosNaoCadastradosLinhaTransporte() {
        return (habilitadoProdutosNaoCadastradosLinhaTransporte == null) ? true : habilitadoProdutosNaoCadastradosLinhaTransporte;
    }
    
    public SupplyNetworkVersion getVersaoMalha() {
        return getLinhaTransporteCompositeKey().getVersaoMalha();
    }
    
    /**
     * Usado para data upload (retorna o valor real do campo, mesmo que seja nulo)
     * @return 
     */
    public Boolean getHabilitadoProdutosNaoCadastradosLinhaTransporteCadastrado() {
        return habilitadoProdutosNaoCadastradosLinhaTransporte;
    }
    
    public Integer getLeadTimePeriodos(CalendarioSimples calendario) {
        return (int) Math.floor(calendario.converteDiasParaPeriodosCalendario(getLeadTimeDiasInteiro()));
    }
    
    public UnitOfMeasure getUnidadeMedidaLoteMinimoMultiploTransporte(Material material, GlobalParameters parametrosGlobais) {
        return (unidadeMedidaLoteMinimoMultiploTransporte == null) ? 
                material.getParametrosProdutoLocation(getLocationDestino()).getUnidadeMedidaPadrao(parametrosGlobais) 
                : unidadeMedidaLoteMinimoMultiploTransporte;
    }
    
    public UnitOfMeasure getUnidadeMedidaLoteMinimoMultiploTransporteCadastrada() {
        return unidadeMedidaLoteMinimoMultiploTransporte;
    }
    
    public Integer getPrioridade() {
        return (prioridade == null) ? Integer.MAX_VALUE : prioridade;
    }
    
    /**
     * Usado para data upload
     * @return 
     */
    public Integer getPrioridadeCadastrada() {
        return prioridade;
    }
    
    public boolean getAtivo() {
        if (transportPlan != null) return transportPlan.active();
        return (ativo == null) ? true : ativo;
    }
    
    public Boolean getAtivoCadastrado() {
        return ativo;
    }
    
    public static Map<Location,List<TransportationLane>> getMapaLinhasTransportePorOrigem(Collection<TransportationLane> linhaTransporteCollection) {
        return linhaTransporteCollection.stream()
                .collect(groupingBy(x -> x.getLocationOrigem()));
    }
    
    public static Map<Location,List<TransportationLane>> getMapaLinhasTransportePorDestino(Collection<TransportationLane> linhaTransporteCollection) {
        return linhaTransporteCollection.stream()
                .collect(groupingBy(x -> x.getLocationDestino()));
    }
    
    public static Map<Location,Map<Material,TransportationLane>> getMapaLinhaTransportePrioritariaInboundPorLocationDestinoProduto(
            Collection<Material> materialCollection, Collection<TransportationLane> linhaTransporteCollection,
            LocalDateTime dataReferenciaStatusMaterial, GlobalParameters parametrosGlobais) {
        
        Map<Location,Map<Material,TransportationLane>> mapaLinhaTransportePrioritariaInboundPorLocationDestinoProduto = new HashMap<>();
        
        Map<Location,List<TransportationLane>> mapaLinhasTransportePorDestino = getMapaLinhasTransportePorDestino(linhaTransporteCollection);
        Set<Location> locationsDestino = new HashSet(mapaLinhasTransportePorDestino.keySet());
        
        for (Location locationDestino : locationsDestino) {
            for (Material material : materialCollection) {
                
                Optional<TransportationLane> optionalLinhaTransporte = mapaLinhasTransportePorDestino.get(locationDestino).stream()
                        .filter(x -> x.verificaSeMaterialPodeSerTransferidoNaLinhaTransporte(material, dataReferenciaStatusMaterial, parametrosGlobais))
                        .sorted(Comparator.comparingInt(x -> x.getLinhaTransporteProduto(material).getPrioridade()))
                        .findFirst();
                
                optionalLinhaTransporte.ifPresent(linhaTransporte ->
                    mapaLinhaTransportePrioritariaInboundPorLocationDestinoProduto
                            .computeIfAbsent(locationDestino, x -> new HashMap<>())
                            .put(material, linhaTransporte));
            }
            // libera memória e agiliza execução
            mapaLinhasTransportePorDestino.remove(locationDestino);
        }
        
        return mapaLinhaTransportePrioritariaInboundPorLocationDestinoProduto;
        
    }
    
    public static Map<Location,Map<Material,Set<TransportationLane>>> getMapaLinhasTransportePrioritariasOutboundPorLocationOrigemProduto(
            Collection<Material> materialCollection, Collection<TransportationLane> linhaTransporteCollection,
            LocalDateTime dataReferenciaStatusMaterial, GlobalParameters parametrosGlobais) {
        
        Map<Location,Map<Material,Set<TransportationLane>>> mapaLinhasTransportePrioritariasOutboundPorLocationOrigemProduto = new HashMap<>();
        
        Map<Location,Map<Material,TransportationLane>> mapaLinhaTransportePrioritariaInboundPorLocationDestinoProduto = getMapaLinhaTransportePrioritariaInboundPorLocationDestinoProduto(
                materialCollection, linhaTransporteCollection, dataReferenciaStatusMaterial, parametrosGlobais);
        
        Map<Location,List<TransportationLane>> getMapaLinhasTransportePorOrigem = getMapaLinhasTransportePorOrigem(linhaTransporteCollection);
        
        for (Location locationOrigem : getMapaLinhasTransportePorOrigem.keySet()) {
            for (Material material : materialCollection) {
                                                
                Set<TransportationLane> linhasTransportePrioritariasComOrigemLocation = getMapaLinhasTransportePorOrigem.get(locationOrigem).stream()
                        .filter(x -> 
                                mapaLinhaTransportePrioritariaInboundPorLocationDestinoProduto.containsKey(x.getLocationDestino()) &&
                                mapaLinhaTransportePrioritariaInboundPorLocationDestinoProduto.get(x.getLocationDestino()).containsKey(material) && 
                                mapaLinhaTransportePrioritariaInboundPorLocationDestinoProduto.get(x.getLocationDestino()).get(material).getLocationOrigem().equals(locationOrigem))
                        .collect(Collectors.toSet());
                
                if (!linhasTransportePrioritariasComOrigemLocation.isEmpty()) {
                    mapaLinhasTransportePrioritariasOutboundPorLocationOrigemProduto
                            .computeIfAbsent(locationOrigem, x -> new HashMap<>())
                            .put(material, linhasTransportePrioritariasComOrigemLocation);
                }
                
            }
        }
        
        return mapaLinhasTransportePrioritariasOutboundPorLocationOrigemProduto;
        
    } 
    
    public Double getLoteMinimoTransporte() {

        return getValorLogisticoNaoNegativoOuZero(
                loteMinimoTransporte,
                "minimum lot");

    }
    public Double getLoteMinimoTransporteCadastrado() {
        return loteMinimoTransporte;
    }

    public OptionalDouble getMultiploTransporte() {

        return (multiploTransporte == null)
                ? OptionalDouble.empty()
                : OptionalDouble.of(multiploTransporte);

    }
    public Double getMultiploTransporteCadastrado() {
        return multiploTransporte;
    }

    /**
     * Valida grandezas logisticas que aceitam ausencia operacional.
     */
    private double getValorLogisticoNaoNegativoOuZero(
            Double valorLogistico,
            String contextoValorLogistico) {

        if (valorLogistico == null) {
            return 0.0d;
        }
        if (!Double.isFinite(valorLogistico) || valorLogistico < 0.0d) {
            throw new IllegalStateException(
                    "Transportation line "
                            + contextoValorLogistico
                            + " must be finite and non-negative for "
                            + getLocationOrigem().getId()
                            + " -> "
                            + getLocationDestino().getId()
                            + ": "
                            + valorLogistico
                            + ".");
        }
        return valorLogistico;

    }
    /**
     * Valida grandezas logisticas opcionais que, quando presentes, ativam uma
     * restricao fisica real no planejamento.
     */
    
}
