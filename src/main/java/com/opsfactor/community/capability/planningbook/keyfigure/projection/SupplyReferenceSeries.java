package com.opsfactor.community.capability.planningbook.keyfigure.projection;

import com.opsfactor.community.capability.planningbook.keyfigure.domain.KeyFigureInterface;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.KeyFigureStandard;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.KeyFigureStandardEnum;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.SupplyReferenceKeyFigure;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.dfudata.DFUDataKeyFigureAbstract;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.dfudata.DFUDataKeyFigurePadrao;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.dfudata.DFUDataKeyFigureCoberturaEstoque;
import com.opsfactor.community.platform.calendar.Calendario;
import com.opsfactor.community.platform.calendar.PeriodoCalendario;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Alinha as séries já filtradas e convertidas do plano de referência ao calendário da grade. */
final class SupplyReferenceSeries {

    private record DestinationShare(LocalDateTime bucketEnd, double fraction) {
    }

    private record Alignment(
            Map<LocalDateTime, List<DestinationShare>> sharesBySourceEnd,
            Map<LocalDateTime, String> unavailablePeriods) {
    }

    private SupplyReferenceSeries() {
    }

    /** Cada série usa a mesma variante de plano, os materiais, o local e a unidade da User View. */
    static void append(KeyFigureProjection main, KeyFigureProjection reference) {

        Calendario mainCalendar = main.getCalendario();
        Calendario referenceCalendar = reference.getCalendario();
        Alignment flows = alignFlows(mainCalendar, referenceCalendar, false);
        Alignment shipmentFlows = alignFlows(mainCalendar, referenceCalendar, true);
        Alignment snapshots = alignSnapshots(mainCalendar, referenceCalendar);
        Alignment initialOnly = alignOpeningSnapshots(mainCalendar, referenceCalendar, true);
        Alignment coverageAlignment = alignCoverage(mainCalendar, referenceCalendar);

        for (KeyFigureInterface source : reference.getKeyFiguresApresentadosEOrdenados()) {
            KeyFigureStandard standard = (KeyFigureStandard) source;
            KeyFigureStandardEnum type = standard.getKeyFigureStandardEnum();
            Alignment alignment = switch (type) {
                case ESTOQUE, ESTOQUE_FISICO_PROJETADO, ESTOQUE_SEGURANCA, ESTOQUE_BLOQUEADO,
                        ESTOQUE_COMPROMETIDO_REMESSAS -> snapshots;
                case ESTOQUE_FISICO_INICIAL, ESTOQUE_LIVRE_INICIAL, ESTOQUE_BLOQUEADO_INICIAL -> initialOnly;
                case OUTBOUND_FIRME, OUTBOUND_REMESSAS_PROJETADAS, SAIDA_ESTOQUE_EMPENHADO,
                        LIBERACAO_ESTOQUE_BLOQUEADO, INBOUND_ESTOQUE_EM_TRANSITO,
                        INBOUND_REMESSAS_EM_SEPARACAO -> shipmentFlows;
                case ESTOQUE_DIAS -> coverageAlignment;
                default -> flows;
            };
            SupplyReferenceKeyFigure series = new SupplyReferenceKeyFigure(source, alignment.unavailablePeriods());
            main.getKeyFiguresApresentadosEOrdenados().add(series);
            for (DFUDataKeyFigureAbstract sourceValue : reference.getDadosKeyFigure(source)) {
                LocalDateTime sourceEnd = referenceCalendar.getUltimaDataHorarioPeriodo(sourceValue.getData());
                for (DestinationShare share : alignment.sharesBySourceEnd().getOrDefault(sourceEnd, List.of())) {
                    if (sourceValue instanceof DFUDataKeyFigureCoberturaEstoque coverage) {
                        main.addDadoDFUKeyFigureCoberturaEstoque(
                                coverage.getLocation(), coverage.getProduto(), share.bucketEnd(), series,
                                coverage.getQuantidadeEstoqueProjetado(), coverage.getSaldoEntradasSaidas());
                    } else {
                        DFUDataKeyFigurePadrao quantity = (DFUDataKeyFigurePadrao) sourceValue;
                        main.addDadoDFUKeyFigurePadrao(
                                quantity.getLocation(), quantity.getProduto(), share.bucketEnd(), series,
                                quantity.getValor() * share.fraction());
                    }
                }
            }
        }

    }

    /** Fluxos físicos de remessa só podem ser somados por períodos inteiros da origem. */
    private static Alignment alignFlows(Calendario main, Calendario reference, boolean requireWholeSourcePeriods) {

        Map<LocalDateTime, List<DestinationShare>> shares = new HashMap<>();
        Map<LocalDateTime, String> unavailable = new HashMap<>();
        int mainOpeningPosition = main.getPosicaoPeriodoPresente() - 1;
        Integer referenceOpeningPosition = reference.getPosicaoPeriodoFinalPassado();
        PeriodoCalendario referenceOpening = referenceOpeningPosition == null ? null
                : reference.getPeriodo(referenceOpeningPosition);
        LocalDateTime referenceOpeningEnd = referenceOpening == null
                ? reference.getDataHorarioInicialPresente().minusSeconds(1) : referenceOpening.dataHorarioFinal();
        LocalDateTime referenceOpeningStart = referenceOpening == null
                ? referenceOpeningEnd : referenceOpening.dataHorarioInicial();
        List<PeriodoCalendario> sourcePeriods = reference.getPeriodos().stream()
                .filter(period -> period.posicaoPeriodo() >= reference.getPosicaoPeriodoPresente())
                .toList();
        int firstCandidate = 0;

        for (PeriodoCalendario target : main.getPeriodos()) {
            LocalDateTime targetEnd = target.dataHorarioFinal();
            if (target.posicaoPeriodo() < mainOpeningPosition) {
                unavailable.put(targetEnd, "Reference plan flows are unavailable before the planning horizon.");
                continue;
            }
            // A abertura da referência tem zero fluxo. A coluna exige o mesmo fechamento,
            // sem incluir datas anteriores ao P−1, exceto quando ambos são posições de abertura.
            if (targetEnd.equals(referenceOpeningEnd)
                    && (target.posicaoPeriodo() == mainOpeningPosition
                        || !target.dataHorarioInicial().isBefore(referenceOpeningStart))) {
                continue;
            }
            while (firstCandidate < sourcePeriods.size()
                    && sourcePeriods.get(firstCandidate).dataHorarioFinal().isBefore(target.dataHorarioInicial())) {
                firstCandidate++;
            }

            List<PeriodoCalendario> contributors = new ArrayList<>();
            long coveredSeconds = 0;
            for (int index = firstCandidate; index < sourcePeriods.size(); index++) {
                PeriodoCalendario source = sourcePeriods.get(index);
                if (source.dataHorarioInicial().isAfter(targetEnd)) {
                    break;
                }
                contributors.add(source);
                coveredSeconds += overlapSeconds(source, target);
            }
            if (coveredSeconds != overlapSeconds(target, target)) {
                unavailable.put(targetEnd, "Reference plan does not cover the full period.");
                continue;
            }
            if (requireWholeSourcePeriods && contributors.stream().anyMatch(source ->
                    source.dataHorarioInicial().isBefore(target.dataHorarioInicial())
                            || source.dataHorarioFinal().isAfter(targetEnd))) {
                unavailable.put(targetEnd, "Shipment flows require whole periods of the reference plan.");
                continue;
            }
            for (PeriodoCalendario source : contributors) {
                double fraction = requireWholeSourcePeriods ? 1.0
                        : (double) overlapSeconds(source, target) / overlapSeconds(source, source);
                shares.computeIfAbsent(source.dataHorarioFinal(), date -> new ArrayList<>())
                        .add(new DestinationShare(targetEnd, fraction));
            }
        }
        return new Alignment(shares, Map.copyOf(unavailable));

    }

    private static long overlapSeconds(PeriodoCalendario first, PeriodoCalendario second) {

        LocalDateTime start = first.dataHorarioInicial().isAfter(second.dataHorarioInicial())
                ? first.dataHorarioInicial() : second.dataHorarioInicial();
        LocalDateTime end = first.dataHorarioFinal().isBefore(second.dataHorarioFinal())
                ? first.dataHorarioFinal() : second.dataHorarioFinal();
        return Math.max(0, ChronoUnit.SECONDS.between(start, end) + 1);

    }

    /** Compara estoques apenas no fechamento em que a referência mediu a posição. */
    private static Alignment alignSnapshots(Calendario main, Calendario reference) {

        Set<LocalDateTime> referenceEnds = new HashSet<>();
        reference.getPeriodos().forEach(period -> referenceEnds.add(period.dataHorarioFinal()));
        Map<LocalDateTime, List<DestinationShare>> shares = new HashMap<>();
        Map<LocalDateTime, String> unavailable = new HashMap<>();
        for (PeriodoCalendario target : main.getPeriodos()) {
            LocalDateTime targetEnd = target.dataHorarioFinal();
            if (referenceEnds.contains(targetEnd)) {
                shares.put(targetEnd, List.of(new DestinationShare(targetEnd, 1)));
            } else {
                unavailable.put(targetEnd, "Reference plan has no stock snapshot at this period close.");
            }
        }
        return new Alignment(shares, Map.copyOf(unavailable));

    }

    /** Aberturas coincidem pelo início do período, embora os dados da grade sejam indexados pelo fechamento. */
    private static Alignment alignOpeningSnapshots(Calendario main, Calendario reference, boolean apenasAberturaInicial) {

        Map<LocalDateTime, LocalDateTime> referenceEndsByStart = new HashMap<>();
        reference.getPeriodos().stream()
                .filter(source -> source.posicaoPeriodo() >= reference.getPosicaoPeriodoPresente()
                        && (!apenasAberturaInicial || source.posicaoPeriodo() == reference.getPosicaoPeriodoPresente()))
                .forEach(source -> referenceEndsByStart.put(source.dataHorarioInicial(), source.dataHorarioFinal()));
        Map<LocalDateTime, List<DestinationShare>> shares = new HashMap<>();
        Map<LocalDateTime, String> unavailable = new HashMap<>();
        for (PeriodoCalendario target : main.getPeriodos()) {
            LocalDateTime sourceEnd = target.posicaoPeriodo() < main.getPosicaoPeriodoPresente()
                    ? null : referenceEndsByStart.get(target.dataHorarioInicial());
            if (sourceEnd == null) {
                unavailable.put(target.dataHorarioFinal(), "Reference plan has no stock snapshot at this period opening.");
            } else {
                shares.computeIfAbsent(sourceEnd, ignored -> new ArrayList<>())
                        .add(new DestinationShare(target.dataHorarioFinal(), 1));
            }
        }
        return new Alignment(shares, Map.copyOf(unavailable));

    }

    /**
     * A cobertura depende da trajetória futura de estoque. Preserva os componentes da
     * métrica apenas quando todas as janelas daquele ponto até o fim coincidem.
     */
    private static Alignment alignCoverage(Calendario main, Calendario reference) {

        List<PeriodoCalendario> targetPeriods = main.getPeriodos();
        List<PeriodoCalendario> sourcePeriods = reference.getPeriodos();
        Map<LocalDateTime, List<DestinationShare>> shares = new HashMap<>();
        Map<LocalDateTime, String> unavailable = new HashMap<>();
        int sourceIndex = sourcePeriods.size() - 1;
        boolean matchingSuffix = true;
        for (int index = targetPeriods.size() - 1; index >= 0; index--) {
            PeriodoCalendario target = targetPeriods.get(index);
            PeriodoCalendario source = sourceIndex >= 0 ? sourcePeriods.get(sourceIndex) : null;
            LocalDateTime targetEnd = target.dataHorarioFinal();
            matchingSuffix = matchingSuffix && source != null
                    && target.dataHorarioInicial().equals(source.dataHorarioInicial())
                    && targetEnd.equals(source.dataHorarioFinal());
            if (matchingSuffix) {
                shares.put(targetEnd, List.of(new DestinationShare(targetEnd, 1)));
            } else {
                unavailable.put(targetEnd, "Stock coverage requires matching remaining periods in both plans.");
            }
            sourceIndex--;
        }
        return new Alignment(shares, Map.copyOf(unavailable));

    }
}
