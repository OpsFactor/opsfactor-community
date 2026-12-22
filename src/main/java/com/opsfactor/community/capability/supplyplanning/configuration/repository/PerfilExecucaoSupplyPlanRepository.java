package com.opsfactor.community.capability.supplyplanning.configuration.repository;


import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository JPA de PerfilExecucaoSupplyPlanRepository.
 */
@Repository
public interface PerfilExecucaoSupplyPlanRepository extends JpaRepository<SupplyPlanExecutionProfile,String> {
	 
    @Query("SELECT DISTINCT pesp FROM SupplyPlanExecutionProfile pesp " +
            "LEFT JOIN FETCH pesp.perfilCalendario " +
            "LEFT JOIN FETCH pesp.setPerfilExecucaoPoliticaEstoques pepe " +
            "LEFT JOIN FETCH pepe.perfilExecucaoPoliticaEstoquesCompositeKey.politicaEstoques")
    List<SupplyPlanExecutionProfile> customFindAll();

    @Query("SELECT DISTINCT pesp FROM SupplyPlanExecutionProfile pesp " +
            "LEFT JOIN FETCH pesp.perfilCalendario " +
            "LEFT JOIN FETCH pesp.setPerfilExecucaoPoliticaEstoques pepe " +
            "LEFT JOIN FETCH pepe.perfilExecucaoPoliticaEstoquesCompositeKey.politicaEstoques " +
            "WHERE pesp.id = :perfilExecucaoSupplyPlanId")
    Optional<SupplyPlanExecutionProfile> customFindById(
            String perfilExecucaoSupplyPlanId);
    
}
