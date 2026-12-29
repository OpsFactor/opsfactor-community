package com.opsfactor.community.capability.supplyplanning.service;

import com.opsfactor.community.capability.demandplanning.demandplan.domain.DemandPlan;
import com.opsfactor.community.capability.masterdata.inventory.inventorypolicy.projection.PoliticaEstoquesProjectionFactory;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.SupplyNetworkVersion;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.projection.SupplyNetworkProjection;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.projection.SupplyNetworkProjectionFactory;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.repository.VersaoMalhaRepository;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.supplyplanning.distributionplan.domain.DistributionPlanItem;
import com.opsfactor.community.capability.supplyplanning.inventoryplan.domain.InventoryPlanItem;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.ConsideredDirectDemandItem;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlan;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.calendar.SupplyPlanSimpleCalendarProfile;
import com.opsfactor.community.capability.transactionaldata.inventory.stock.projection.EstoqueProjectionFactory;
import com.opsfactor.community.platform.calendar.CalendarioSimples;
import com.opsfactor.community.platform.utility.Constantes;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Reposição do canal com entrega imediata e oferta ilimitada na origem interna.
 * O único insumo de consumo é o forecast alternativo. O Demand Plan vinculado
 * conserva o baseline regular e, por isso, não pode ser relido como sell-out.
 */
@Service
@RequiredArgsConstructor
public class SelloutSupplyService {

    private final SupplyNetworkProjectionFactory malhas;
    private final VersaoMalhaRepository versoes;
    private final EstoqueProjectionFactory estoques;
    private final PoliticaEstoquesProjectionFactory politicas;
    private final EntityManager entityManager;
    private final ObjectProvider<SupplyPlanService> supplyPlanService;
    private final ObjectProvider<FonteRecebimentos> recebimentos;

    /** Uma folha do forecast na unidade de demanda. O horizonte inclui períodos sem movimento. */
    public record Consumo(Location cliente, Material material, LocalDateTime periodo,
                          UnitOfMeasure unidade, double quantidade) {

        public Consumo {

            Objects.requireNonNull(cliente);
            Objects.requireNonNull(material);
            Objects.requireNonNull(periodo);
            Objects.requireNonNull(unidade);
            if (cliente.getTipoLocation() != Location.TipoLocation.CLIENTE_FINAL
                    || !Double.isFinite(quantidade) || quantidade < 0) {
                throw new IllegalArgumentException("Invalid sell-out for " + cliente.getId() + "/" + material.getId());
            }

        }

    }

    public record Par(Location cliente, Material material) {}

    /** Cada parcela da carteira pertence a exatamente um estado logístico. */
    public record Recebimento(Location origem, LocalDateTime expedicao, int periodoRecebimento,
                              double quantidade, boolean transito, boolean separacao) {}

    /** As ordens abertas são fornecidas pela edição que possui a capacidade de sell-out. */
    public interface FonteRecebimentos {

        Map<Par, List<Recebimento>> carregar(SupplyNetworkProjection malha, SupplyNetworkVersion versao,
                                             CalendarioSimples calendario, Set<Location> clientes,
                                             Set<Material> materiais, Map<Par, UnitOfMeasure> unidades);

    }

    /**
     * O saldo usa o recebimento. A colaboração usa a expedição futura total,
     * incluindo ordens firmes ainda não expedidas. Trânsito já expedido só entra no saldo.
     * O plano e suas linhas são gravados na mesma transação.
     */
    @Transactional
    public Map<Consumo, Double> projetar(DemandPlan plano, List<Consumo> consumos) {

        if (consumos.isEmpty()) return Map.of();
        Objects.requireNonNull(plano.getId(), "Persist the Demand Plan before calculating replenishment.");
        Map<Par, List<Consumo>> series = new LinkedHashMap<>();
        Map<Par, UnitOfMeasure> unidades = new HashMap<>();
        Set<Location> clientes = new HashSet<>();
        Set<Material> materiais = new HashSet<>();
        for (Consumo consumo : consumos) {
            Par par = new Par(consumo.cliente(), consumo.material());
            series.computeIfAbsent(par, chave -> new ArrayList<>()).add(consumo);
            clientes.add(par.cliente());
            materiais.add(par.material());
            if (!consumo.unidade().equals(unidades.computeIfAbsent(par, chave -> consumo.unidade()))) {
                throw new IllegalArgumentException("Inconsistent sell-out units for " + par);
            }
        }

        SupplyNetworkVersion versao = resolverVersao(plano.getPerfilExecucaoDemandPlan().getVersaoMalhaSelloutId());
        var malha = malhas.getSupplyNetworkProjection(versao.getId());
        var parametros = malha.getCadastroEParametrosProjection();
        var conversao = malha.getConversaoUnidadeMedidaProjection();
        var calendario = plano.getCalendarioDoDemandPlanSemHistorico(parametros);
        var politica = politicas.getPoliticaEstoquesProjection(calendario, parametros);
        var estoque = estoques.getEstoqueProjectionLocationProduto(plano.getDataInicioPlano(), clientes,
                materiais, conversao, parametros, parametros.getParametrosGlobais().getUnidadeMedidaPadraoSNP());
        var carteira = recebimentos.getObject().carregar(malha, versao, calendario, clientes, materiais, unidades);

        // Nova rodada substitui exclusivamente o suporte anterior deste Demand Plan.
        excluirSuporte(plano);
        SupplyPlan suporte = criarSuporte(plano, versao, calendario);
        Map<Consumo, Double> expedicoes = new HashMap<>();
        for (var entrada : series.entrySet()) {
            Par par = entrada.getKey();
            var cliente = par.cliente();
            var material = par.material();
            var unidade = unidades.get(par);
            var serie = entrada.getValue();
            serie.sort(Comparator.comparing(Consumo::periodo));
            validarHorizonte(serie, calendario);

            // A opção de considerar saldo requer fotografia explícita, inclusive se o saldo for zero.
            if (estoque.getEstoques(cliente, material).isEmpty()) {
                throw new IllegalArgumentException("Missing opening stock for " + cliente.getId()
                        + "/" + material.getId() + " on " + plano.getDataInicioPlano());
            }
            double inicial = estoque.getEstoques(cliente, material).stream().mapToDouble(item ->
                    item.getTotalQuantity() * conversao.getConversaoParaUnidadeDestino(material, item.getUom(), unidade)).sum();
            double[] alvos = new double[serie.size()];
            for (int periodo = 0; periodo < serie.size(); periodo++) {
                double valor = politica.getSNPEstoqueSegurancaDrpOuTargetKanban(periodo, material, cliente);
                if (valor == 0) continue;
                alvos[periodo] = switch (politica.getSNPModeloCalculoSafetyStock(periodo, material, cliente)) {
                    case QUANTITY -> valor * conversao.getConversaoParaUnidadeDestino(material,
                            parametros.getSNPUnidadeMedidaPadrao(material, cliente), unidade);
                    case DAYS -> cobertura(serie, calendario, periodo, valor);
                };
            }

            var movimentos = carteira.getOrDefault(par, List.of());
            var saldos = calcular(serie, calendario, inicial, alvos, movimentos);
            gravarSerie(suporte, malha, calendario, serie, inicial, alvos, movimentos, saldos);
            for (int periodo = 0; periodo < serie.size(); periodo++) {
                expedicoes.put(serie.get(periodo), saldos.get(periodo).sellin());
            }
        }
        return expedicoes;

    }

    /** Nenhum plano operacional é atingido, mesmo quando vinculado à mesma demanda. */
    @Transactional
    public void excluirSuporte(DemandPlan plano) {

        Objects.requireNonNull(plano.getId());
        List<Long> ids = entityManager.createQuery(
                        "select s.id from SupplyPlan s where s.demandPlan.id = :id and s.selloutSupport = true", Long.class)
                .setParameter("id", plano.getId()).getResultList();
        for (Long id : ids) supplyPlanService.getObject().deleteSupplyPlan(id);

    }

    /** A única malha cadastrada é inequívoca. Com várias, exigir a escolha do planejador. */
    private SupplyNetworkVersion resolverVersao(String id) {

        if (id != null && !id.isBlank()) {
            return versoes.findById(id).orElseThrow(() -> new IllegalArgumentException("Unknown supply network " + id));
        }
        var cadastradas = versoes.findAll();
        if (cadastradas.size() != 1) {
            throw new IllegalArgumentException("Select a supply network version for sell-out replenishment.");
        }
        return cadastradas.getFirst();

    }

    /** Congela a mesma grade simples do Demand Plan e mantém a referência auditável à rodada. */
    private SupplyPlan criarSuporte(DemandPlan plano, SupplyNetworkVersion versao, CalendarioSimples calendario) {

        SupplyPlan suporte = new SupplyPlan();
        suporte.setDemandPlan(plano);
        suporte.setSelloutSupport(true);
        suporte.setVersaoMalha(versao);
        suporte.setDataInicioPlano(plano.getDataInicioPlano());
        suporte.setDataFimPlano(plano.getDataFimPlano());
        suporte.setTamanhoBucket(plano.getTamanhoBucket());
        suporte.setPerfilCalendarioSupplyPlan(new SupplyPlanSimpleCalendarProfile(
                suporte, plano.getTamanhoBucket(), calendario.getNumeroPeriodosFuturos()));
        suporte.setHorarioGeracao(plano.getHorarioGeracao());
        suporte.setUsuarioGeradorPlano(plano.getUsuarioGeradorPlano());
        String sufixo = " - Sell-out Collaboration";
        String nome = Objects.toString(plano.getDescricao(), "Demand Plan " + plano.getId());
        suporte.setDescricao(nome.substring(0, Math.min(nome.length(), 255 - sufixo.length())) + sufixo);
        entityManager.persist(suporte);
        return suporte;

    }

    /** Não interpretar lacunas, duplicidades ou períodos fora do horizonte como demanda zero. */
    static void validarHorizonte(List<Consumo> serie, CalendarioSimples calendario) {

        if (serie.size() != calendario.getNumeroPeriodosFuturos()) {
            throw new IllegalArgumentException("Incomplete sell-out horizon for " + serie.getFirst());
        }
        for (int periodo = 0; periodo < serie.size(); periodo++) {
            if (calendario.getPosicaoPeriodo(serie.get(periodo).periodo()) != periodo) {
                throw new IllegalArgumentException("Missing or duplicate sell-out period: " + serie.get(periodo));
            }
        }

    }

    /** Dias de cobertura após o fechamento. O último intervalo é proporcional aos dias reais do bucket. */
    static double cobertura(List<Consumo> serie, CalendarioSimples calendario, int periodo, double dias) {

        if (!Double.isFinite(dias) || dias < 0) throw new IllegalArgumentException("Invalid stock coverage.");
        double alvo = 0;
        for (int futuro = periodo + 1; futuro < serie.size() && dias > 0; futuro++) {
            double duracao = calendario.getNumeroDiasNoPeriodo(futuro);
            alvo += serie.get(futuro).quantidade() * Math.min(1, dias / duracao);
            dias -= duracao;
        }
        return alvo;

    }

    record Saldo(double reposicao, double estoqueFinal, double sellin) {}

    /** Balanço por cliente/material. A expedição e a entrada podem pertencer a períodos diferentes. */
    static List<Saldo> calcular(List<Consumo> serie, CalendarioSimples calendario, double inicial,
                                double[] alvos, List<Recebimento> movimentos) {

        if (!Double.isFinite(inicial)) throw new IllegalArgumentException("Invalid opening stock.");
        double[] entradas = new double[serie.size()];
        double[] firmes = new double[serie.size()];
        for (Recebimento movimento : movimentos) {
            if (!Double.isFinite(movimento.quantidade()) || movimento.quantidade() < 0) {
                throw new IllegalArgumentException("Invalid scheduled receipt.");
            }
            int recebimento = Math.max(0, movimento.periodoRecebimento());
            if (recebimento < entradas.length) entradas[recebimento] += movimento.quantidade();
            if (!movimento.transito()) {
                int expedicao = Math.max(0, calendario.getPosicaoPeriodo(movimento.expedicao()));
                if (expedicao < firmes.length) firmes[expedicao] += movimento.quantidade();
            }
        }
        List<Saldo> resultado = new ArrayList<>(serie.size());
        double saldo = inicial;
        for (int periodo = 0; periodo < serie.size(); periodo++) {
            if (!Double.isFinite(alvos[periodo]) || alvos[periodo] < 0) {
                throw new IllegalArgumentException("Invalid stock target.");
            }
            saldo += entradas[periodo] - serie.get(periodo).quantidade();
            double reposicao = Math.max(0, alvos[periodo] - saldo);
            saldo += reposicao;
            resultado.add(new Saldo(reposicao, saldo, reposicao + firmes[periodo]));
        }
        return resultado;

    }

    /** Parcelas com a mesma chave física devem gerar uma só linha de distribuição. */
    private static class Parcelas {

        double planejada;
        double firmeSemRemessa;
        double emSeparacao;
        double emTransito;

    }

    /**
     * O plano é novo e as chaves são conhecidas. persist permite agrupar os INSERTs
     * pelo batch JDBC sem o SELECT por chave composta que seria feito por merge.
     */
    private void gravarSerie(SupplyPlan suporte, SupplyNetworkProjection malha, CalendarioSimples calendario,
                             List<Consumo> serie, double inicial, double[] alvos,
                             List<Recebimento> movimentos, List<Saldo> saldos) {

        Consumo primeiro = serie.getFirst();
        Map<DistributionPlanItem.DistributionPlanItemKey, Parcelas> distribuicao = new LinkedHashMap<>();
        gravarEstoque(suporte, primeiro, calendario.getUltimoSegundoPeriodo(-1), inicial, 0);
        for (int periodo = 0; periodo < serie.size(); periodo++) {
            Consumo consumo = serie.get(periodo);
            Saldo saldo = saldos.get(periodo);
            LocalDateTime fechamento = calendario.getUltimaDataHorarioPeriodo(periodo);
            gravarEstoque(suporte, consumo, fechamento, saldo.estoqueFinal(), alvos[periodo]);
            ConsideredDirectDemandItem demanda = new ConsideredDirectDemandItem(
                    new ConsideredDirectDemandItem.DemandaDiretaConsideradaLinhaCompositeKey(
                            suporte, consumo.cliente(), consumo.material(), fechamento));
            demanda.setUnidadeMedida(consumo.unidade());
            demanda.setQuantidadePlanoDemandaOriginal(consumo.quantidade());
            demanda.setQuantidadeDemandaDiretaPlanoDemandaIrrestrita(consumo.quantidade());
            demanda.setQuantidadeDemandaDiretaPlanoDemandaRestrita(consumo.quantidade());
            entityManager.persist(demanda);

            if (saldo.reposicao() <= 0) continue;
            // Só a reposição adicional é instantânea. Pedidos existentes mantêm suas datas.
            Location origem = malha.getLocationOrigemPrioritaria(Location.TipoLocation.INTERNA,
                    suporte.getVersaoMalha(), consumo.cliente(), consumo.material(), consumo.periodo(), null)
                    .orElseThrow(() -> new IllegalArgumentException("No internal source for sell-out replenishment: "
                            + consumo.cliente().getId() + "/" + consumo.material().getId() + " at " + consumo.periodo()));
            var chave = new DistributionPlanItem.DistributionPlanItemKey(suporte, consumo.cliente(),
                    origem, consumo.material(), fechamento, fechamento);
            distribuicao.computeIfAbsent(chave, item -> new Parcelas()).planejada += saldo.reposicao();
        }
        for (var movimento : movimentos) {
            int periodo = Math.max(0, movimento.periodoRecebimento());
            if (periodo >= serie.size() && (movimento.transito()
                    || calendario.getPosicaoPeriodo(movimento.expedicao()) >= serie.size())) continue;
            var chave = new DistributionPlanItem.DistributionPlanItemKey(suporte, primeiro.cliente(),
                    movimento.origem(), primeiro.material(), movimento.expedicao(),
                    calendario.getUltimoSegundoPeriodo(periodo));
            var parcelas = distribuicao.computeIfAbsent(chave, item -> new Parcelas());
            if (movimento.transito()) parcelas.emTransito += movimento.quantidade();
            else if (movimento.separacao()) parcelas.emSeparacao += movimento.quantidade();
            else parcelas.firmeSemRemessa += movimento.quantidade();
        }

        // Sem restrições de oferta, as visões restrita e de trabalho coincidem com a irrestrita.
        distribuicao.forEach((chave, parcelas) -> {
            var linha = new DistributionPlanItem(chave);
            linha.setUnidadeMedida(primeiro.unidade());
            linha.setQuantidadeOrdemPlanejadaIrrestrita(parcelas.planejada);
            linha.setQuantidadeOrdemPlanejadaRestrita(parcelas.planejada);
            linha.setQuantidadeOrdemPlanejadaTrabalho(parcelas.planejada);
            linha.setQuantidadeRemessaEmTransito(parcelas.emTransito);
            linha.setQuantidadeRemessaEmSeparacao(parcelas.emSeparacao);
            linha.setQuantidadeSaldoSemRemessa(parcelas.firmeSemRemessa);
            double firme = parcelas.firmeSemRemessa + parcelas.emSeparacao;
            linha.setQuantidadeOrdemFirmeIrrestrita(firme);
            linha.setQuantidadeOrdemFirmeRestrita(firme);
            linha.setQuantidadeOrdemFirmeTrabalho(firme);
            linha.registraAtendimentoHeuristico(firme);
            entityManager.persist(linha);
        });

    }

    /** Fotografia de abertura e fechamentos do cliente. Recebimentos pertencem à distribuição. */
    private void gravarEstoque(SupplyPlan suporte, Consumo consumo, LocalDateTime data, double saldo, double alvo) {

        var linha = new InventoryPlanItem(new InventoryPlanItem.InventoryPlanLinhaCompositeKey(
                suporte, consumo.cliente(), consumo.material(), data));
        linha.setUnidadeMedida(consumo.unidade());
        linha.setQuantidadeEstoqueLivreProjetadoIrrestrito(saldo);
        linha.setQuantidadeEstoqueLivreProjetadoRestrito(saldo);
        linha.setQuantidadeEstoqueLivreProjetadoTrabalho(saldo);
        linha.setQuantidadeEstoqueSegurancaIrrestrito(alvo);
        linha.setQuantidadeEstoqueSegurancaRestrito(alvo);
        entityManager.persist(linha);

    }

}
