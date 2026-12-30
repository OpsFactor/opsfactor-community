package com.opsfactor.community.capability.masterdata.network.location.repository;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.location.domain.LocationAbstract;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.List;


/**
 * Repository JPA de LocationRepository.
 */
@Repository
public interface LocationRepository extends JpaRepository<Location,String> {

    List<Location> findAll();

    /** Identificadores escalares evitam carregar cada linha e suas duas pontas por lazy loading. */
    @Query("select distinct t.linhaTransporteCompositeKey.locationOrigem.id, "
            + "t.linhaTransporteCompositeKey.locationDestino.id from TransportationLane t "
            + "where t.linhaTransporteCompositeKey.locationOrigem.id in ?1 "
            + "or t.linhaTransporteCompositeKey.locationDestino.id in ?1")
    List<Object[]> findVersionedLaneEndpoints(Collection<String> ids);

    @Query("select t.originId, t.destinationId from NetworkLane t where t.originId in ?1 or t.destinationId in ?1")
    List<Object[]> findSharedLaneEndpoints(Collection<String> ids);

    /** Ler os dois papéis no mesmo SELECT permite validar apenas os trechos tocados pelo lote. */
    @Query("select t.legId, t.originId, t.destinationId, o.tipoLocation, d.tipoLocation from NetworkLeg t "
            + "left join Location o on o.id = t.originId left join Location d on d.id = t.destinationId "
            + "where t.originId in ?1 or t.destinationId in ?1")
    List<Object[]> findTransportLegEndpoints(Collection<String> ids);

    /**
     * Valida o estado final das duas pontas. O lote pode transferir o papel de transbordo
     * de uma ponta à outra sem criar um trecho sem terminal. Até três leituras por lote.
     */
    default void validateTransportRoles(Collection<Location> locations) {

        Map<String, Boolean> terminalById = new HashMap<>();
        Set<String> entering = new HashSet<>();
        Set<String> leaving = new HashSet<>();
        for (Location location : locations) {
            if (!location.changedTransshipmentRole()) continue;
            boolean terminal = location.getTipoLocation() == LocationAbstract.TipoLocation.PONTO_TRANSBORDO;
            terminalById.put(location.getId(), terminal);
            (terminal ? entering : leaving).add(location.getId());
        }
        if (!entering.isEmpty()) {
            rejectTransshipmentLane(findVersionedLaneEndpoints(entering));
            rejectTransshipmentLane(findSharedLaneEndpoints(entering));
        }
        if (leaving.isEmpty()) return;
        for (Object[] leg : findTransportLegEndpoints(leaving)) {
            boolean origin = terminalById.getOrDefault((String) leg[1], leg[3] == LocationAbstract.TipoLocation.PONTO_TRANSBORDO);
            boolean destination = terminalById.getOrDefault((String) leg[2], leg[4] == LocationAbstract.TipoLocation.PONTO_TRANSBORDO);
            if (!origin && !destination) {
                throw new IllegalArgumentException("Transportation Leg " + leg[0] + " (" + leg[1] + " -> " + leg[2]
                        + ") requires a Transshipment Point at origin or destination. Update the leg before changing locationType.");
            }
        }

    }

    /** Uma ponta de linha precisa manter papel operacional, mesmo em uma malha inativa. */
    private static void rejectTransshipmentLane(List<Object[]> lanes) {

        if (lanes.isEmpty()) return;
        Object[] pair = lanes.getFirst();
        throw new IllegalArgumentException("Transportation Lane " + pair[0] + " -> " + pair[1]
                + " cannot start or end at a Transshipment Point. Update the lane before changing locationType.");

    }

    /** Valida o conjunto de participantes em um único acesso, sem materializar a malha. */
    @Query("select l.id from Location l where l.id in ?1 and l.tipoLocation = ?2")
    List<String> findIdsByIdInAndTipoLocation(Collection<String> ids, LocationAbstract.TipoLocation tipo);

    List<Location> findByTipoLocationIn(Collection<LocationAbstract.TipoLocation> tiposLocation);

    /**
     * Realiza join fetch do parametrosLocation, clusterLocations e parametrosClusterLocations
     * @return
     */
    @Query("SELECT DISTINCT l FROM Location l")
    List<Location> customFindAllWithParametros();

    /** Carrega também os grupos usados no snapshot mestre de clientes, sem consultas adicionais. */
    @Query("SELECT DISTINCT l FROM Location l "
            + "LEFT JOIN FETCH l.referenceLocationForProductLocationParameters "
            + "LEFT JOIN FETCH l.economicGroup "
            + "WHERE l.id <> '0'")
    List<Location> customFindAllSemDefault();

    /**
     * Carrega o arquivo mestre de locations com referencias e valores de
     * caracteristicas em uma consulta batch, sem N+1 no mapper de download.
     */
    @Query("SELECT DISTINCT l FROM Location l "
            + "LEFT JOIN FETCH l.mapaLocationAtributo "
            + "LEFT JOIN FETCH l.referenceLocationForProductLocationParameters "
            + "WHERE l.id <> '0'")
    List<Location> customFindAllSemDefaultWithCharacteristics();

    /** Carrega os valores existentes das locations recebidas para merge. */
    @Query("SELECT DISTINCT l FROM Location l "
            + "LEFT JOIN FETCH l.mapaLocationAtributo "
            + "WHERE l.id IN :locationIds")
    List<Location> findAllByIdWithCharacteristics(Collection<String> locationIds);

    /** Carrega em lote os três to-one de UOM usados pela capacidade logística estática. */
    @Query("SELECT DISTINCT l FROM Location l "
            + "LEFT JOIN FETCH l.unidadeMedidaCapacidadeArmazenagem "
            + "LEFT JOIN FETCH l.unidadeMedidaCapacidadeInbound "
            + "LEFT JOIN FETCH l.unidadeMedidaCapacidadeOutbound")
    List<Location> customFindAllJoinLogisticsCapacityUnits();

    /** Variante limitada ao escopo de locations da rodada, preservando o envelope batch. */
    @Query("SELECT DISTINCT l FROM Location l "
            + "LEFT JOIN FETCH l.unidadeMedidaCapacidadeArmazenagem "
            + "LEFT JOIN FETCH l.unidadeMedidaCapacidadeInbound "
            + "LEFT JOIN FETCH l.unidadeMedidaCapacidadeOutbound "
            + "WHERE l.id IN :locationIds")
    List<Location> customFindAllByIdJoinLogisticsCapacityUnits(Collection<String> locationIds);

    // OVERRIDES SAVE E DELETE PARA @CACHEEVICT -------------------------------------------------------------------------------------------
    // limpa caches dependentes em chamadas de saveAll e deleteAll (cacheEvict nao funciona em metodos @Override dos serviços de integração)
    /**
     * Salva location mestre e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    public <S extends Location> S save(S entity);

    /**
     * Salva locations mestres em lote e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    <S extends Location> List<S> saveAll(Iterable<S> entities);

    /**
     * Remove location mestre e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    public void delete(Location entity);

    /**
     * Remove locations mestres em lote e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAll(Iterable<? extends Location> entities);


    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAllInBatch(Iterable<Location> entities);


    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteInBatch(Iterable<Location> entities);

}
