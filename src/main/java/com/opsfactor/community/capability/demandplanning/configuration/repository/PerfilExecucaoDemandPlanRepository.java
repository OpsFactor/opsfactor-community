package com.opsfactor.community.capability.demandplanning.configuration.repository;

import com.opsfactor.community.capability.demandplanning.configuration.domain.DemandPlanningExecutionProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository JPA de PerfilExecucaoDemandPlanRepository.
 */
@Repository
public interface PerfilExecucaoDemandPlanRepository extends JpaRepository<DemandPlanningExecutionProfile, String> {

    /** Jobs resolvem bucket/horizonte após a transação curta; carregar a receita evita lazy detached. */
    @Override
    @EntityGraph(type = EntityGraph.EntityGraphType.LOAD, attributePaths = "perfilCalendario")
    Optional<DemandPlanningExecutionProfile> findById(String id);

    /*
     * Community carrega apenas os relacionamentos usados pela tela e pela rodada
     * estatistica basica. Campos de MAPE/auto-fit existem temporariamente na
     * entidade para compatibilidade JPA, mas nao devem ser buscados como grafo
     * padrao desta edicao.
     */
    @Query("SELECT pedp FROM DemandPlanningExecutionProfile pedp " +
            "LEFT JOIN FETCH pedp.perfilCalendario " +
            "LEFT JOIN FETCH pedp.unidadeMedidaPadraoDP")
    public List<DemandPlanningExecutionProfile> customFindAll();

    @Query("SELECT pedp FROM DemandPlanningExecutionProfile pedp " +
            "LEFT JOIN FETCH pedp.perfilCalendario " +
            "LEFT JOIN FETCH pedp.unidadeMedidaPadraoDP " +
            "WHERE pedp.id = :id")
    public Optional<DemandPlanningExecutionProfile> customFindById(String id);

    // OVERRIDES SAVE E DELETE PARA @CACHEEVICT -------------------------------------------------------------------------------------------
    // limpa caches dependentes em chamadas de saveAll e deleteAll (cacheEvict nao funciona em metodos @Override dos serviços de integração)
    /**
     * Salva perfil de execucao Demand Planning e invalida snapshot de parametros Demand Planning.
     */
    @Override
    public <S extends DemandPlanningExecutionProfile> S save(S entity);

    /**
     * Salva perfis de execucao Demand Planning em lote e invalida snapshot de parametros Demand Planning.
     */
    @Override
    <S extends DemandPlanningExecutionProfile> List<S> saveAll(Iterable<S> entities);

    /**
     * Remove perfil de execucao Demand Planning e invalida snapshot de parametros Demand Planning.
     */
    @Override
    public void delete(DemandPlanningExecutionProfile entity);

    /**
     * Remove perfis de execucao Demand Planning em lote e invalida snapshot de parametros Demand Planning.
     */
    @Override
    void deleteAll(Iterable<? extends DemandPlanningExecutionProfile> entities);

}
