package com.opsfactor.community.capability.supplyplanning.supplyplan.repository;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Produto;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.DemandaDiretaConsideradaLinha;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Set;

/**
 * Repository JPA de DemandaDiretaConsideradaLinhaRepository.
 */
@Repository
public interface DemandaDiretaConsideradaLinhaRepository extends JpaRepository<DemandaDiretaConsideradaLinha, DemandaDiretaConsideradaLinha.DemandaDiretaConsideradaLinhaCompositeKey> {

    /**
     * Verifica de forma leve se a fotografia de demanda direta do Supply Plan
     * foi persistida e pode ser preservada em uma reexecucao.
     *
     * @param supplyPlanId identificador do Supply Plan.
     * @return {@code true} quando existe ao menos uma linha da fotografia.
     */
    boolean existsByDemandaDiretaConsideradaLinhaCompositeKeySupplyPlanId(Long supplyPlanId);
     
    /**
     * Remove linhas de demanda direta considerada do Supply Plan informado.
     */
    @Transactional
    public void removeAllByDemandaDiretaConsideradaLinhaCompositeKeySupplyPlanId(Long supplyPlanId);

    /**
     * Copia a demanda direta irrestrita para o campo restrito do Supply Plan informado.
     */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true) // https://www.baeldung.com/spring-data-jpa-modifying-annotation
    @Query("UPDATE DemandaDiretaConsideradaLinha ddc "
            + "SET ddc.quantidadeDemandaDiretaPlanoDemandaRestrita = ddc.quantidadeDemandaDiretaPlanoDemandaIrrestrita, "
            + "ddc.quantidadeDemandaDiretaCarteiraRestrita = ddc.quantidadeDemandaDiretaCarteiraIrrestrita, "
            + "ddc.quantidadeRemessaEmSeparacaoAtendidaRestrita = CASE "
            + "WHEN ddc.quantidadeRemessaEmSeparacao IS NULL OR ddc.quantidadeDemandaDiretaCarteiraIrrestrita IS NULL THEN NULL "
            + "WHEN ddc.quantidadeDemandaDiretaCarteiraIrrestrita < ddc.quantidadeRemessaEmSeparacao THEN ddc.quantidadeDemandaDiretaCarteiraIrrestrita "
            + "ELSE ddc.quantidadeRemessaEmSeparacao END, "
            + "ddc.quantidadeSaldoSemRemessaAtendidaRestrita = CASE "
            + "WHEN ddc.quantidadeRemessaEmSeparacao IS NULL OR ddc.quantidadeDemandaDiretaCarteiraIrrestrita IS NULL THEN NULL "
            + "WHEN ddc.quantidadeDemandaDiretaCarteiraIrrestrita <= ddc.quantidadeRemessaEmSeparacao THEN 0.0 "
            + "ELSE ddc.quantidadeDemandaDiretaCarteiraIrrestrita - ddc.quantidadeRemessaEmSeparacao END "
            + "WHERE ddc.demandaDiretaConsideradaLinhaCompositeKey.supplyPlan.id = :supplyPlanId")
    public void atualizaPlanoRestritoComPlanoIrrestrito(Long supplyPlanId);

    @Query("SELECT dpril FROM DemandaDiretaConsideradaLinha dpril " +
            "LEFT JOIN FETCH dpril.demandaDiretaConsideradaLinhaCompositeKey.supplyPlan sp " +
            "LEFT JOIN FETCH dpril.demandaDiretaConsideradaLinhaCompositeKey.location loc " +
            "LEFT JOIN FETCH dpril.demandaDiretaConsideradaLinhaCompositeKey.material mat " +
            "LEFT JOIN FETCH dpril.unidadeMedida um " +
            "WHERE dpril.demandaDiretaConsideradaLinhaCompositeKey.supplyPlan = :supplyPlan")
    public Collection<DemandaDiretaConsideradaLinha> customFindAllBySupplyPlan(SupplyPlan supplyPlan);

    @Query("SELECT dpril FROM DemandaDiretaConsideradaLinha dpril " +
            "LEFT JOIN FETCH dpril.demandaDiretaConsideradaLinhaCompositeKey.supplyPlan sp " +
            "LEFT JOIN FETCH dpril.demandaDiretaConsideradaLinhaCompositeKey.location loc " +
            "LEFT JOIN FETCH dpril.demandaDiretaConsideradaLinhaCompositeKey.material mat " +
            "LEFT JOIN FETCH dpril.unidadeMedida um " +
            "WHERE dpril.demandaDiretaConsideradaLinhaCompositeKey.supplyPlan = :supplyPlan " +
            "AND dpril.demandaDiretaConsideradaLinhaCompositeKey.dataReferencia BETWEEN :dataInicial AND :dataFinal")
    public Collection<DemandaDiretaConsideradaLinha> customFindAllBySupplyPlanAndDataReferenciaBetween(
            SupplyPlan supplyPlan,
            LocalDateTime dataInicial,
            LocalDateTime dataFinal);

    @Query("SELECT dpril FROM DemandaDiretaConsideradaLinha dpril " +
            "LEFT JOIN FETCH dpril.demandaDiretaConsideradaLinhaCompositeKey.supplyPlan sp " +
            "LEFT JOIN FETCH dpril.demandaDiretaConsideradaLinhaCompositeKey.location loc " +
            "LEFT JOIN FETCH dpril.demandaDiretaConsideradaLinhaCompositeKey.material mat " +
            "LEFT JOIN FETCH dpril.unidadeMedida um " +
            "WHERE dpril.demandaDiretaConsideradaLinhaCompositeKey.supplyPlan = :supplyPlan " +
            "AND loc = :location")
    public Collection<DemandaDiretaConsideradaLinha> customFindAllBySupplyPlanAndLocation(SupplyPlan supplyPlan, Location location);

    @Query("SELECT dpril FROM DemandaDiretaConsideradaLinha dpril " +
            "LEFT JOIN FETCH dpril.demandaDiretaConsideradaLinhaCompositeKey.supplyPlan sp " +
            "LEFT JOIN FETCH dpril.demandaDiretaConsideradaLinhaCompositeKey.location loc " +
            "LEFT JOIN FETCH dpril.demandaDiretaConsideradaLinhaCompositeKey.material mat " +
            "LEFT JOIN FETCH dpril.unidadeMedida um " +
            "WHERE dpril.demandaDiretaConsideradaLinhaCompositeKey.supplyPlan.id IN :supplyPlanIds")
    public Collection<DemandaDiretaConsideradaLinha> customFindAllBySupplyPlanSet(Set<Long> supplyPlanIds);

    /** Consulta em lote as vendas locais na célula ou no intervalo de períodos selecionado. */
    @Query("select linha from DemandaDiretaConsideradaLinha linha "
            + "join fetch linha.demandaDiretaConsideradaLinhaCompositeKey.material material "
            + "join fetch linha.demandaDiretaConsideradaLinhaCompositeKey.location loc "
            + "left join fetch linha.unidadeMedida "
            + "where linha.demandaDiretaConsideradaLinhaCompositeKey.supplyPlan.id = :planId "
            + "and loc = :location and material in :materials "
            + "and linha.demandaDiretaConsideradaLinhaCompositeKey.dataReferencia between :inicio and :fim "
            + "and (linha.quantidadeRemessaSaidaSolicitada > 0 or linha.quantidadeSaldoLocalSemRemessaAtendido > 0)")
    Collection<DemandaDiretaConsideradaLinha> findLocalOutboundInPeriods(
            @Param("planId") Long planId, @Param("location") Location location,
            @Param("materials") Collection<Produto> materials,
            @Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim);

    /** Limpa somente o saldo comercial já derivado quando o plano perde sua origem física atual. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update DemandaDiretaConsideradaLinha linha set linha.quantidadeSaldoLocalSemRemessaAtendido = null "
            + "where linha.demandaDiretaConsideradaLinhaCompositeKey.supplyPlan.id = :planId "
            + "and linha.quantidadeSaldoLocalSemRemessaAtendido is not null")
    void limpaSaldoLocalSemRemessaAtendido(@Param("planId") Long planId);

    boolean existsByDemandaDiretaConsideradaLinhaCompositeKeySupplyPlanIdAndQuantidadeRemessaSaidaSolicitadaGreaterThan(
            Long supplyPlanId, double quantidade);

}
