package com.opsfactor.community.capability.planningbook.keyfigure.projection;

import com.opsfactor.community.capability.planningbook.keyfigure.domain.KeyFigureInterface;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.KeyFigureStandard;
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
        Alignment flows = alignFlows(mainCalendar, referenceCalendar);
        Alignment snapshots = alignSnapshots(mainCalendar, referenceCalendar);
        Alignment coverageAlignment = alignCoverage(mainCalendar, referenceCalendar);

        for (KeyFigureInterface source : reference.getKeyFiguresApresentadosEOrdenados()) {
            KeyFigureStandard standard = (KeyFigureStandard) source;
            Alignment alignment = switch (standard.getKeyFigureStandardEnum()) {
                case ESTOQUE, ESTOQUE_SEGURANCA, INBOUND_ESTOQUE_EM_TRANSITO -> snapshots;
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

    /** Rateia fluxos por duração da interseção e só compara buckets integralmente cobertos. */
    private static Alignment alignFlows(Calendario main, Calendario reference) {

        Map<LocalDateTime, List<DestinationShare>> shares = new HashMap<>();
        Map<LocalDateTime, String> unavailable = new HashMap<>();
        List<PeriodoCalendario> sourcePeriods = reference.getPeriodos().stream()
                .filter(period -> period.posicaoPeriodo() >= reference.getPosicaoPeriodoPresente())
                .toList();
        int firstCandidate = 0;

        for (PeriodoCalendario target : main.getPeriodos()) {
            LocalDateTime targetEnd = target.dataHorarioFinal();
            if (target.posicaoPeriodo() < main.getPosicaoPeriodoPresente()) {
                unavailable.put(targetEnd, "Reference plan flows are unavailable in the opening stock period.");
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
            for (PeriodoCalendario source : contributors) {
                double fraction = (double) overlapSeconds(source, target) / overlapSeconds(source, source);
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
