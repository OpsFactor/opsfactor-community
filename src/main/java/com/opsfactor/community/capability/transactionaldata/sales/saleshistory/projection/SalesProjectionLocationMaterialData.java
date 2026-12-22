package com.opsfactor.community.capability.transactionaldata.sales.saleshistory.projection;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.capability.masterdata.demand.dfu.projection.DFU;
import com.opsfactor.community.capability.masterdata.demand.dfu.projection.LocationProjection;
import com.opsfactor.community.capability.masterdata.demand.dfu.projection.MaterialProjection;
import com.opsfactor.community.capability.transactionaldata.common.aggregation.projection.AggregatedByLocationMaterialUOMDate;
import com.opsfactor.community.platform.calendar.CalendarioSimples;
import com.opsfactor.community.platform.calendar.Calendario;
import com.opsfactor.community.platform.utility.FuncoesMap;
import com.pivovarit.function.ThrowingFunction;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.experimental.SuperBuilder;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Projection material/location/data para consolidacao rapida de vendas
 * historicas observadas.
 *
 * <p>No Community a venda historica funcional e sell-out quantitativo, mas a
 * projection nao sabe qual documento alimentou os agregados. Essa neutralidade
 * permite que o Enterprise complemente sell-in ou sales orders na factory
 * privada sem trocar consumidores de forecast, Demand Analysis ou Planning
 * Book.</p>
 */
@SuperBuilder
@Getter
public class SalesProjectionLocationMaterialData extends SalesProjectionAbstract {
    
    /**
     * Indice material -> location -> data -> agregados sales. O desenho permite
     * consultar rapidamente por DFU, material, location ou periodo sem voltar
     * ao banco durante forecast e Planning Book.
     *
     * <p>O `@Builder.Default` e importante porque varias bordas de teste e
     * simulacao criam snapshots vazios via builder. Snapshot vazio e valido;
     * mapa nulo indica projection quebrada e nao deve aparecer como NPE tardio
     * em rotinas de forecast.</p>
     */
    @Builder.Default
    @Getter(AccessLevel.NONE)
    private Map<Material,Map<Location,Map<LocalDate,Set<AggregatedByLocationMaterialUOMDate>>>> mapaVendasAgregadasPorPeriodo = new HashMap<>();

    /**
     * Testa a presença de documentos no intervalo fechado, pelo índice já materializado.
     * Um lançamento de quantidade zero é observação. Uma primeira venda posterior
     * à origem da previsão não comprova que a DFU já existia no histórico.
     */
    public boolean temRegistroSalesNoPeriodo(Material material, Location location, LocalDate inicio, LocalDate fim) {

        var registros = mapaVendasAgregadasPorPeriodo.getOrDefault(material, Collections.emptyMap()).get(location);
        if (registros == null) return false;
        for (LocalDate data : registros.keySet()) {
            if (!data.isBefore(inicio) && !data.isAfter(fim)) return true;
        }
        return false;

    }

    public Set<DFU> getDFUsComSales() {
        Set<DFU> dfus = new HashSet<>();
        for (Material produto : mapaVendasAgregadasPorPeriodo.keySet()) {
            for (Location location : mapaVendasAgregadasPorPeriodo.get(produto).keySet()) {
                dfus.add(new DFU(produto, location));
            }
        }
        return dfus;
    }
    
    public Optional<Integer> getUltimoPeriodoComSales() {
        
        Optional<LocalDate> optionalUltimaDataSales = mapaVendasAgregadasPorPeriodo.values().stream()
                .flatMap(x -> x.values().stream())
                .flatMap(x -> x.keySet().stream())
                .max(Comparator.comparing(LocalDate::toEpochDay));
        
        return optionalUltimaDataSales
                .map(dataSales -> getCalendario().getPosicaoPeriodo(dataSales));
        
    }
    
    public Optional<Integer> getPrimeiroPeriodoComSales() {
        
        Optional<LocalDate> optionalPrimeiraDataSales = mapaVendasAgregadasPorPeriodo.values().stream()
                .flatMap(x -> x.values().stream())
                .flatMap(x -> x.keySet().stream())
                .min(Comparator.comparing(LocalDate::toEpochDay));
        
        return optionalPrimeiraDataSales
                .map(dataSales -> getCalendario().getPosicaoPeriodo(dataSales));
        
    }
    
    public Set<Material> getMateriaisComSales() {
        return mapaVendasAgregadasPorPeriodo.keySet();
    }

    public Set<Material> getMateriaisComSalesNaLocation(Location location) {
        return mapaVendasAgregadasPorPeriodo
                .entrySet()
                .stream()
                .filter(entry -> entry.getValue().keySet().contains(location))
                .map(entry -> entry.getKey())
                .collect(Collectors.toSet());
    }

    public Set<Location> getLocationsComSales() {
        return mapaVendasAgregadasPorPeriodo.values().stream()
                .flatMap(x -> x.keySet().stream())
                .collect(Collectors.toSet());
    }
    
    public Set<Location> getLocationsComSales(Material material) {
        return mapaVendasAgregadasPorPeriodo.getOrDefault(material, new HashMap<>()).keySet();
    }
    
    public void addSalesAgregado(AggregatedByLocationMaterialUOMDate aggregatedByLocationMaterialUOMDate) {

        validaSalesAgregadoObrigatorio(
                aggregatedByLocationMaterialUOMDate,
                "location-material-date sales projection");
        validaSalesAgregadoMaterialObrigatorio(
                aggregatedByLocationMaterialUOMDate.getMaterial(),
                "location-material-date sales projection");
        validaSalesAgregadoLocationObrigatoria(
                aggregatedByLocationMaterialUOMDate.getLocation(),
                "location-material-date sales projection");
        validaSalesAgregadoReferenceDateObrigatoria(
                aggregatedByLocationMaterialUOMDate.getReferenceDate(),
                "location-material-date sales projection");

        mapaVendasAgregadasPorPeriodo
                .computeIfAbsent(aggregatedByLocationMaterialUOMDate.getMaterial(), x -> new HashMap<>())
                .computeIfAbsent(aggregatedByLocationMaterialUOMDate.getLocation(), x -> new HashMap<>())
                .computeIfAbsent(aggregatedByLocationMaterialUOMDate.getReferenceDate(), x -> new HashSet<>())
                .add(aggregatedByLocationMaterialUOMDate);

    }
    
    public Set<AggregatedByLocationMaterialUOMDate> getSetSalesConsolidado() {
        
        return mapaVendasAgregadasPorPeriodo
                .values().parallelStream()
                .flatMap(x -> x.values().stream())
                .flatMap(x -> x.values().stream())
                .flatMap(x -> x.stream())
                .collect(Collectors.toSet());
        
    }

    public Set<AggregatedByLocationMaterialUOMDate> getSetSalesConsolidado(Material material) {

        return mapaVendasAgregadasPorPeriodo
                .getOrDefault(material, new HashMap<>())
                .values().parallelStream()
                .flatMap(x -> x.values().stream())
                .flatMap(x -> x.stream())
                .collect(Collectors.toSet());

    }

    public Set<AggregatedByLocationMaterialUOMDate> getSetSalesConsolidado(Material produto, LocalDate data) {
        
        if (!mapaVendasAgregadasPorPeriodo.containsKey(produto)) return new HashSet<>();
        
        return mapaVendasAgregadasPorPeriodo
                .get(produto)
                .values().parallelStream()
                .map(x -> x.getOrDefault(data, new HashSet<>()))
                .flatMap(x -> x.stream())
                .collect(Collectors.toSet());
        
    }
    
    public Set<AggregatedByLocationMaterialUOMDate> getSetSalesConsolidado(Material produto, Location location) {
        
        return mapaVendasAgregadasPorPeriodo
                .getOrDefault(produto, new HashMap<>())
                .getOrDefault(location, new HashMap<>())
                .values().parallelStream()
                        .flatMap(x -> x.stream())
                        .collect(Collectors.toSet());
        
    }

    public Map<Integer, Double> getQuantidadeTotalSalesPorPeriodo(MaterialProjection materialProjection, LocationProjection locationProjection, UnitOfMeasure unidadeMedida) {

        return mapaVendasAgregadasPorPeriodo
                .entrySet()
                .parallelStream()
                .filter(entry -> materialProjection.getMaterialSet().contains(entry.getKey()))
                .flatMap(entry -> entry.getValue().entrySet().parallelStream())
                .filter(entry -> locationProjection.getLocationSet().contains(entry.getKey()))
                .flatMap(entry -> entry.getValue().values().stream())
                .flatMap(x -> x.stream())
                .collect(Collectors.groupingBy(
                        x -> calendario.getPosicaoPeriodo(x.getReferenceDate()),
                        Collectors.summingDouble(x -> x.getTotalQuantity() * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(x.getMaterial(), x.getUom(), unidadeMedida))
                ));

    }

    public Set<AggregatedByLocationMaterialUOMDate> getSetSalesConsolidado(Location location, Material produto, LocalDate data) {
        
        return mapaVendasAgregadasPorPeriodo
                .getOrDefault(produto, new HashMap<>())
                .getOrDefault(location, new HashMap<>())
                .getOrDefault(data, new HashSet<>());

    }

    public Set<AggregatedByLocationMaterialUOMDate> getSetSalesConsolidado(Location location, LocalDate data) {
        return mapaVendasAgregadasPorPeriodo
                .values()
                .stream()
                .flatMap(subMapa -> subMapa
                        .getOrDefault(location, new HashMap<>())
                        .getOrDefault(data, new HashSet<>()).stream())
                .collect(Collectors.toSet());
    }

    public Set<AggregatedByLocationMaterialUOMDate> getSetSalesConsolidado(Location location) {
        return mapaVendasAgregadasPorPeriodo
                .values()
                .stream()
                .flatMap(subMapa -> subMapa
                        .getOrDefault(location, new HashMap<>())
                        .values()
                        .stream())
                .flatMap(Set::stream)
                .collect(Collectors.toSet());
    }

    // EXTRAÇÃO QUANTIDADE SALES MATERIAL/PERIODO
    public double getQuantidadeSales(Material produto, LocalDate data, UnitOfMeasure unidadeMedida) {
        
        return getSetSalesConsolidado(produto, data).stream()
                .map(ThrowingFunction.unchecked(x -> x.getTotalQuantity() * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(produto, x.getUom(), unidadeMedida)))
                .mapToDouble(x -> x)
                .sum();
        
    }

    public double getQuantidadeSales(Set<DFU> dfus,  UnitOfMeasure unidadeMedida) {
        return dfus
                .parallelStream()
                .mapToDouble(dfu -> getQuantidadeSales(dfu.getProduto(), dfu.getLocation(), unidadeMedida))
                .sum();
    }
    
    // EXTRAÇÃO QUANTIDADE SALES MATERIAL/LOCATION/PERIODO
    public double getQuantidadeSales(Material produto, Location location, Calendario calendario, int posicaoPeriodo, UnitOfMeasure unidadeMedida) {
        if (calendario == null
                || this.calendario == null) {
            throw getIncompatibleSalesProjectionCalendarException(calendario);
        }
        // Igualdade de bucket nominal não basta: uma semana cheia e uma semana
        // técnica podem ter a mesma granularidade e janelas distintas.
        LocalDate inicioConsulta = calendario.getPrimeiraDataPeriodo(posicaoPeriodo);
        LocalDate fimConsulta = calendario.getUltimaDataPeriodo(posicaoPeriodo);
        int posicaoNaProjection = this.calendario.getPosicaoPeriodo(fimConsulta);
        if (!inicioConsulta.equals(this.calendario.getPrimeiraDataPeriodo(posicaoNaProjection))
                || !fimConsulta.equals(this.calendario.getUltimaDataPeriodo(posicaoNaProjection))) {
            throw getIncompatibleSalesProjectionCalendarException(calendario);
        }
        return getQuantidadeSales(produto, location, calendario.getUltimaDataPeriodo(posicaoPeriodo), unidadeMedida);
    }
    public double getQuantidadeSales(Material produto, Location location, int posicaoPeriodo, UnitOfMeasure unidadeMedida) {
        return getQuantidadeSales(produto, location, calendario.getUltimaDataPeriodo(posicaoPeriodo), unidadeMedida);
    }
    public double getQuantidadeSales(Location location, int posicaoPeriodo, UnitOfMeasure unidadeMedida) {
        return getQuantidadeSales(location, calendario.getUltimaDataPeriodo(posicaoPeriodo), unidadeMedida);
    }
    public double getQuantidadeSales(Material produto, int posicaoPeriodo, UnitOfMeasure unidadeMedida) {
        return getQuantidadeSales(produto, calendario.getUltimaDataPeriodo(posicaoPeriodo), unidadeMedida);
    }
    public double getQuantidadeSales(Collection<Material> produtos, Location location, int posicaoPeriodo, UnitOfMeasure unidadeMedida) {
        LocalDate dataReferencia = calendario.getUltimaDataPeriodo(posicaoPeriodo);

        return mapaVendasAgregadasPorPeriodo.entrySet()
                .stream()
                .filter(entry -> produtos.contains(entry.getKey()))
                .mapToDouble(entry -> entry.getValue()
                            .getOrDefault(location, new HashMap<>())
                            .getOrDefault(dataReferencia, new HashSet<>())
                            .stream()
                            .map(ThrowingFunction.unchecked(x -> x.getTotalQuantity() * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(entry.getKey(), x.getUom(), unidadeMedida)))
                            .mapToDouble(x -> x)
                            .sum())
                .sum();
    }
    public double getQuantidadeSales(Material produto, Location location, LocalDate data, UnitOfMeasure unidadeMedida) {
        return getSetSalesConsolidado(location, produto, data).stream()
                .map(ThrowingFunction.unchecked(x -> x.getTotalQuantity() * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(produto, x.getUom(), unidadeMedida)))
                .mapToDouble(x -> x)
                .sum();
    }
    public double getQuantidadeSales(Location location, LocalDate data, UnitOfMeasure unidadeMedida) {
        return getSetSalesConsolidado(location, data).stream()
                .map(ThrowingFunction.unchecked(x -> x.getTotalQuantity() * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(x.getMaterial(), x.getUom(), unidadeMedida)))
                .mapToDouble(x -> x)
                .sum();
    }

    private IllegalArgumentException getIncompatibleSalesProjectionCalendarException(
            Calendario calendarioConsulta) {

        return new IllegalArgumentException(
                "SalesProjectionLocationMaterialData requires the query calendar bucket to match the projection calendar bucket; query bucket="
                        + getTamanhoBucket(calendarioConsulta)
                        + ", projection bucket="
                        + getTamanhoBucket(this.calendario)
                        + ". Build or query the sales projection with a calendar using the same bucket.");

    }

    private static String getTamanhoBucket(Calendario calendario) {

        return calendario == null ? "null"
                : String.valueOf(calendario.getTamanhoBucket(calendario.getPosicaoPeriodoPresente()));

    }
    public double getQuantidadeSales(Location location, UnitOfMeasure unidadeMedida) {
        return getSetSalesConsolidado(location).stream()
                .map(ThrowingFunction.unchecked(x -> x.getTotalQuantity() * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(x.getMaterial(), x.getUom(), unidadeMedida)))
                .mapToDouble(x -> x)
                .sum();
    }
    public double getQuantidadeSales(Material produto, UnitOfMeasure unidadeMedida) {
        return FuncoesMap.flattenMapToStream(
                mapaVendasAgregadasPorPeriodo.getOrDefault(produto, new HashMap<>()),
                AggregatedByLocationMaterialUOMDate.class)
                .map(ThrowingFunction.unchecked(x -> x.getTotalQuantity() * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(x.getMaterial(), x.getUom(), unidadeMedida)))
                .mapToDouble(x -> x)
                .sum();
    }

    public double getQuantidadeSales(Material produto, Location location, UnitOfMeasure unidadeMedida) {
        return mapaVendasAgregadasPorPeriodo
                .getOrDefault(produto, new HashMap<>())
                .getOrDefault(location, new HashMap<>())
                .values()
                .stream()
                .flatMap(set -> set.stream())
                .map(ThrowingFunction.unchecked(x -> x.getTotalQuantity() * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(x.getMaterial(), x.getUom(), unidadeMedida)))
                .mapToDouble(x -> x)
                .sum();
    }

    public double getQuantidadeSales(UnitOfMeasure unidadeMedida) {
        return getSetSalesConsolidado().stream()
                .map(ThrowingFunction.unchecked(x -> x.getTotalQuantity() * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(x.getMaterial(), x.getUom(), unidadeMedida)))
                .mapToDouble(x -> x)
                .sum();
    }
    public double getQuantidadeSales(Material produto, Location location, LocalDate dataInicial, LocalDate dataFinal, UnitOfMeasure unidadeMedida) {
        return getSetSalesConsolidado(produto, location).stream()
                .filter(x ->
                        (x.getReferenceDate().isAfter(dataInicial) || x.getReferenceDate().isEqual(dataInicial))
                        && (x.getReferenceDate().isBefore(dataFinal) || x.getReferenceDate().isEqual(dataFinal)))
                .map(ThrowingFunction.unchecked(x -> x.getTotalQuantity() * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(produto, x.getUom(), unidadeMedida)))
                .mapToDouble(x -> x)
                .sum();
    }

}
