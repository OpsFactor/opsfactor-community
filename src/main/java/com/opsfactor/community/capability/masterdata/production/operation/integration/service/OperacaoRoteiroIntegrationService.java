package com.opsfactor.community.capability.masterdata.production.operation.integration.service;

import com.opsfactor.community.platform.integration.validation.IntegrationFieldValidation;

import com.opsfactor.community.capability.masterdata.production.operation.domain.RoutingOperation;
import com.opsfactor.community.capability.masterdata.production.operation.domain.UnidadeTempoOperacao;
import com.opsfactor.community.capability.masterdata.production.productionresource.domain.ProductionResource;
import com.opsfactor.community.capability.masterdata.production.routing.domain.Routing;
import com.opsfactor.community.capability.masterdata.production.operation.repository.OperacaoRoteiroRepository;
import com.opsfactor.community.capability.masterdata.production.productionresource.repository.RecursoProdutivoRepository;
import com.opsfactor.community.capability.masterdata.production.routing.repository.RoteiroRepository;
import com.opsfactor.community.platform.integration.service.IntegrationPersistenceValidation;
import com.opsfactor.community.platform.exception.DataUploadException;
import com.opsfactor.community.platform.utility.FuncoesMap;
import com.opsfactor.community.platform.utility.fileprocessing.ProcessedFile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.opsfactor.community.platform.integration.service.IntegrationSupportDataValidation.getMapaPorIdObrigatorio;

/**
 * Carga e exportacao das operacoes basicas de roteiro usadas pelo Supply Planning Community.
 *
 * <p>Este contrato descreve somente consumo tecnico de capacidade produtiva:
 * recurso, duração e unidade temporal. Quantidade-base e UOM pertencem ao
 * cabeçalho do roteiro. Setup
 * detalhado, manutencao, custos de recurso, turnos e line scheduling pertencem
 * ao OpsFactor Enterprise e nao aparecem neste arquivo de carga.</p>
 */
@Component
@Slf4j
public class OperacaoRoteiroIntegrationService {

    /**
     * Repository de recursos produtivos usados pelas operacoes do roteiro.
     */
    @Autowired
    private RecursoProdutivoRepository recursoProdutivoRepository;

    /**
     * Repository dos roteiros pai das operacoes.
     */
    @Autowired
    private RoteiroRepository roteiroRepository;

    /**
     * Repository das operacoes de roteiro persistidas.
     */
    @Autowired
    private OperacaoRoteiroRepository operacaoRoteiroRepository;

    /**
     * Exporta as operacoes de roteiro no layout Community.
     *
     * <p>O arquivo contém apenas recurso, sequência, duração e unidade temporal.
     * Quantidade-base e UOM são exportadas pelo cabeçalho do roteiro. Setup detalhado, turnos, custos e line
     * scheduling nao fazem parte deste contrato.</p>
     */
    public List<List<Object>> getFile() {

        List<List<Object>> linhasArquivo = new ArrayList<>();

        List<Object> linhaHeader = new ArrayList<>();
        linhaHeader.add("Routing Id");
        linhaHeader.add("Operation Sequence (Integer number)");
        linhaHeader.add("Production Resource Id");
        linhaHeader.add("Operation Duration");
        linhaHeader.add("Time Unit (S, M, H or D; default H)");

        linhasArquivo.add(linhaHeader);

        // The administrative snapshot fetches routing and resource in one query, avoiding lazy N+1 reads.
        for (RoutingOperation operacaoRoteiro : operacaoRoteiroRepository.customFindAllForFront()) {
            Routing roteiro = operacaoRoteiro.getRoteiro();
            List<Object> linhaDados = new ArrayList<>();
            linhaDados.add(roteiro.getId());
            linhaDados.add(operacaoRoteiro.getPosicao());
            linhaDados.add(operacaoRoteiro.getRecursoProdutivo().getId());
            linhaDados.add(operacaoRoteiro.getTempoPorQuantidadeBaseCadastrado());
            linhaDados.add(operacaoRoteiro.getUnidadeTempoOperacao().getCodigo());
            linhasArquivo.add(linhaDados);
        }
        return linhasArquivo;

    }

    /**
     * Importa operacoes de roteiro a partir do arquivo manual.
     *
     * <p>O metodo carrega roteiros, recursos, operacoes existentes e UOMs uma
     * vez no inicio, indexa em mapas e entao processa linhas sem consultar o
     * banco a cada registro.</p>
     */
    public String saveFile(ProcessedFile processedFile) throws DataUploadException {

        validaProcessedFile(processedFile);

        List<ProductionResource> recursoProdutivo = recursoProdutivoRepository.findAll();
        List<Routing> roteiros = roteiroRepository.findAll();
        List<RoutingOperation> operacoesRoteiro = operacaoRoteiroRepository.customFindAll();

        /*
         * Essas listas sao snapshots de support data usados em memoria durante
         * todo o upload. Falhar aqui deixa claro que o problema veio da consulta
         * base, antes de `Collectors.toMap` ou getters encadeados esconderem a
         * origem em NullPointerException.
         */
        Map<String, ProductionResource> mapaRecursoProdutivo = getMapaPorIdObrigatorio(
                recursoProdutivo,
                ProductionResource::getId,
                "Production resource snapshot");
        Map<String, Routing> mapaRoteiros = getMapaPorIdObrigatorio(
                roteiros,
                Routing::getId,
                "Routing snapshot");
        Map<String, Map<String, RoutingOperation>> mapaOperacoesRoteiro =
                getMapaOperacoesRoteiroExistentes(operacoesRoteiro);
        List<RoutingOperation> listaObjetosASalvar = new ArrayList<>();
        List<RoutingOperation> listaObjetosADeletar = new ArrayList<>();

        for (int i = 0; i < processedFile.getFileRows().size(); i++) {
            int posicaoLinha = i + 1;
            List<String> linhaAtual = processedFile.getFileRowAsStringListWithEmptyFieldsAsEmptyStrings(i);
            // 1a linha é o header e deve ser ignorada
            if (i > 0) {
                // check de # colunas
                if (linhaAtual.size() > 6) {
                    throw new DataUploadException("Number of columns does not match template file at line " + (i + 1));
                }

                String routingId = (linhaAtual.size() >= 1) ? linhaAtual.get(0) : "";
                // Validate the uploaded key before looking it up or creating a record.
                IntegrationFieldValidation.validateInputIdentifier(routingId, "Routing Id at line " + (i + 1));
                String sequence = (linhaAtual.size() >= 2) ? linhaAtual.get(1) : "";
                String productionResourceId = (linhaAtual.size() >= 3) ? linhaAtual.get(2) : "";
                String operationDuration = (linhaAtual.size() >= 4) ? linhaAtual.get(3) : "";
                String timeUnit = (linhaAtual.size() >= 5) ? linhaAtual.get(4) : "";
                String delete = (linhaAtual.size() >= 6) ? linhaAtual.get(5) : "";

                // posição da operação deve ter sido preenchida e ser um inteiro
                if (sequence.equals("")) {
                    throw new DataUploadException("Sequence is empty at line " + (i + 1));
                }
                Integer posicaoOperacao;
                try {
                    posicaoOperacao = Integer.valueOf(sequence);
                } catch (NumberFormatException numberFormatException) {
                    throw new DataUploadException(
                            "Sequence is not a valid Integer number at line " + (i + 1) + " : no decimals should be used.",
                            numberFormatException);
                }

                // roteiro é obrigatório
                Routing optionalRoteiro = Optional.ofNullable(mapaRoteiros.get(routingId))
                        .orElseThrow(() -> new DataUploadException("Routing Id not found at line " + posicaoLinha));

                // Deletion resolves only the existing operation key; duration/resource may be invalid.
                if (delete.trim().equalsIgnoreCase("D")) {
                    Map<String, RoutingOperation> operacoesPorRoteiro = mapaOperacoesRoteiro.get(posicaoOperacao.toString());
                    RoutingOperation operacaoExistente = operacoesPorRoteiro == null
                            ? null : operacoesPorRoteiro.get(routingId);
                    if (operacaoExistente == null) {
                        throw new DataUploadException("Routing operation not found for deletion at line " + posicaoLinha);
                    }
                    listaObjetosADeletar.add(operacaoExistente);
                    continue;
                }

                // recurso produtivo é obrigatório
                ProductionResource optionalRecursoProdutivo = Optional.ofNullable(mapaRecursoProdutivo.get(productionResourceId))
                        .orElseThrow(() -> new DataUploadException("Production Resource Id not found at line " + posicaoLinha));

                // busca objeto em lista no banco de dados ou cria um novo
                RoutingOperation operacaoRoteiro = FuncoesMap.getOrAddElementoDeNestedMap(
                        mapaOperacoesRoteiro,
                        RoutingOperation.class,
                        () -> new RoutingOperation(new RoutingOperation.OperacaoRoteiroCompositeKey(
                                posicaoOperacao, optionalRoteiro)),
                        posicaoOperacao.toString(), routingId);

                operacaoRoteiro.setRecursoProdutivo(optionalRecursoProdutivo);

                if (!operationDuration.equals("")) {
                    try {
                        operacaoRoteiro.setTempoPorQuantidadeBase(Double.valueOf(operationDuration));
                    } catch (NumberFormatException numberFormatException) {
                        throw new DataUploadException(
                                "Invalid operation duration at line " + (i + 1) + " : should be a decimal number with '.' as decimal and no thousands separator.",
                                numberFormatException);
                    }
                }

                try {
                    operacaoRoteiro.setUnidadeTempoOperacao(
                            UnidadeTempoOperacao.deCodigoOuPadrao(timeUnit));
                } catch (IllegalArgumentException illegalArgumentException) {
                    throw new DataUploadException(
                            illegalArgumentException.getMessage() + " at line " + (i + 1),
                            illegalArgumentException);
                }

                try {
                    operacaoRoteiro.valida();
                } catch (IllegalStateException illegalStateException) {
                    /*
                     * A validacao da entidade traz o contexto funcional da
                     * inconsistência. O upload apenas acrescenta a linha do
                     * arquivo, preservando a causa original para diagnostico.
                     */
                    throw new DataUploadException(
                            illegalStateException.getMessage() + " at line " + (i + 1),
                            illegalStateException);
                }

                listaObjetosASalvar.add(operacaoRoteiro);
            }
        }

        try {
            IntegrationPersistenceValidation.validaSavedEntityCollection(
                    operacaoRoteiroRepository.saveAll(listaObjetosASalvar),
                    "Routing Operation saved collection",
                    listaObjetosASalvar.size());
        } catch (DataAccessException dataAccessException) {
            throw new DataUploadException(
                    "Error saving Routing Operations " + dataAccessException.toString(),
                    dataAccessException);
        }

        if (listaObjetosADeletar.size() > 0) {
            try {
                operacaoRoteiroRepository.deleteAll(listaObjetosADeletar);
                return "Routing Operation data uploaded and items marked for deletion removed";
            } catch (DataAccessException dataAccessException) {
                throw new DataUploadException(
                        "Error deleting Routing Operations " + dataAccessException.toString(),
                        dataAccessException);
            }
        }
        return "Routing Operation data uploaded";
    }

    /**
     * Valida o envelope de arquivo antes de acessar linhas do upload.
     *
     * <p>Arquivo nulo representa erro de chamada do controller/pipeline de
     * upload, nao arquivo vazio. Arquivo vazio continua valido e resultara em
     * nenhum objeto salvo, preservando o comportamento historico.</p>
     */
    private void validaProcessedFile(ProcessedFile processedFile) throws DataUploadException {

        if (processedFile == null) {
            throw new DataUploadException("Routing Operation upload file is required.");
        }
        if (processedFile.getFileRows() == null) {
            throw new DataUploadException("Routing Operation upload rows are required.");
        }

    }

    /**
     * Indexa operacoes de roteiro ja persistidas por sequencia e roteiro.
     *
     * <p>A chave composta e usada para reaproveitar operacoes existentes durante
     * o upload. Se algum item persistido vier sem posicao, roteiro ou id de
     * roteiro, continuar criaria uma operacao nova em paralelo ou falharia em
     * getter encadeado sem contexto funcional.</p>
     */
    private Map<String, Map<String, RoutingOperation>> getMapaOperacoesRoteiroExistentes(
            List<RoutingOperation> operacaoRoteiroList) throws DataUploadException {

        if (operacaoRoteiroList == null) {
            throw new DataUploadException("Routing Operation snapshot returned null.");
        }

        Map<String, Map<String, RoutingOperation>> mapaOperacoesRoteiro = new LinkedHashMap<>();
        for (int indice = 0;
             indice < operacaoRoteiroList.size();
             indice++) {
            RoutingOperation operacaoRoteiro = operacaoRoteiroList.get(indice);
            if (operacaoRoteiro == null) {
                throw new DataUploadException("Routing Operation snapshot returned null item at index " + indice + ".");
            }

            RoutingOperation.OperacaoRoteiroCompositeKey operacaoRoteiroCompositeKey =
                    operacaoRoteiro.getOperacaoRoteiroCompositeKey();
            if (operacaoRoteiroCompositeKey == null) {
                throw new DataUploadException("Routing Operation snapshot returned item without primary key at index " + indice + ".");
            }
            if (operacaoRoteiroCompositeKey.getPosicao() == null) {
                throw new DataUploadException("Routing Operation snapshot returned item without sequence at index " + indice + ".");
            }

            Routing roteiro = operacaoRoteiroCompositeKey.getRoteiro();
            if (roteiro == null) {
                throw new DataUploadException("Routing Operation snapshot returned item without routing at index " + indice + ".");
            }
            if (roteiro.getId() == null || roteiro.getId().isBlank()) {
                throw new DataUploadException("Routing Operation snapshot returned item without routing id at index " + indice + ".");
            }

            String posicaoOperacao = operacaoRoteiroCompositeKey.getPosicao().toString();
            Map<String, RoutingOperation> mapaOperacoesRoteiroPorRoteiro =
                    mapaOperacoesRoteiro.computeIfAbsent(
                            posicaoOperacao,
                            ignored -> new LinkedHashMap<>());
            if (mapaOperacoesRoteiroPorRoteiro.put(roteiro.getId(), operacaoRoteiro) != null) {
                throw new DataUploadException(
                        "Routing Operation snapshot returned duplicated operation "
                                + posicaoOperacao
                                + " for routing "
                                + roteiro.getId()
                                + ".");
            }
        }

        return mapaOperacoesRoteiro;

    }

}
