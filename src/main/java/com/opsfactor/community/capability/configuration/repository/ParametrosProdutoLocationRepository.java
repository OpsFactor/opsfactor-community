package com.opsfactor.community.capability.configuration.repository;

import com.opsfactor.community.capability.configuration.domain.MaterialLocationParameters;
import com.opsfactor.community.capability.masterdata.network.location.domain.LocationAbstract;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Repositorio dos parametros operacionais material-location disponiveis no
 * Community.
 *
 * <p>A entidade Community nao possui mapa de caracteristicas material-location.
 * Esse mapa alimenta filtros DFU e estruturas de agregacao Enterprise. Por isso
 * as queries deste repositorio fazem fetch somente dos relacionamentos
 * Many-to-One necessarios para carga, projections e calculos basicos.</p>
 */
@Repository
public interface ParametrosProdutoLocationRepository extends JpaRepository<MaterialLocationParameters,MaterialLocationParameters.ParametrosProdutoLocationCompositeKey> {

    @Query("SELECT DISTINCT ppl FROM MaterialLocationParameters ppl "
        + "LEFT JOIN FETCH ppl.parametrosProdutoLocationCompositeKey.produto p "
        + "LEFT JOIN FETCH ppl.parametrosProdutoLocationCompositeKey.location l "
        + "LEFT JOIN FETCH ppl.unidadeMedidaLoteMinimoMultiploProducao umlmmp "
        + "LEFT JOIN FETCH ppl.unidadeMedidaPadrao ump")
    public List<MaterialLocationParameters> customFindAllComFetchAtributosManyToOne();

    /** Restringe o snapshot de parâmetros aos materiais solicitados. */
    @Query("SELECT ppl FROM MaterialLocationParameters ppl "
            + "JOIN FETCH ppl.parametrosProdutoLocationCompositeKey.produto p "
            + "JOIN FETCH ppl.parametrosProdutoLocationCompositeKey.location l "
            + "LEFT JOIN FETCH ppl.unidadeMedidaLoteMinimoMultiploProducao "
            + "LEFT JOIN FETCH ppl.unidadeMedidaPadrao "
            + "WHERE p.id IN :materialIds")
    List<MaterialLocationParameters> findForMaterialIds(@Param("materialIds") Collection<String> materialIds);

    public List<MaterialLocationParameters> findByParametrosProdutoLocationCompositeKeyLocationId(String locationId);
    public List<MaterialLocationParameters> findByParametrosProdutoLocationCompositeKeyLocationTipoLocation(LocationAbstract.TipoLocation tipoLocation);

    // OVERRIDES SAVE E DELETE PARA @CACHEEVICT -------------------------------------------------------------------------------------------
    // limpa caches dependentes em chamadas de saveAll e deleteAll (cacheEvict nao funciona em metodos @Override dos serviços de integração)
    /**
     * Salva parametros material-location e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    public <S extends MaterialLocationParameters> S save(S entity);

    /**
     * Salva parametros material-location em lote e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    <S extends MaterialLocationParameters> List<S> saveAll(Iterable<S> entities);

    /**
     * Remove parametros material-location e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    public void delete(MaterialLocationParameters entity);

    /**
     * Remove parametros material-location em lote e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAll(Iterable<? extends MaterialLocationParameters> entities);


    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAllInBatch(Iterable<MaterialLocationParameters> entities);


    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteInBatch(Iterable<MaterialLocationParameters> entities);

}
