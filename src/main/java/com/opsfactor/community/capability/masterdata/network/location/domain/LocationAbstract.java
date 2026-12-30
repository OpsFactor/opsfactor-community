package com.opsfactor.community.capability.masterdata.network.location.domain;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.opsfactor.community.platform.utility.MetodosUtilidade;
import lombok.*;

import jakarta.persistence.*;
import java.util.Arrays;
import java.util.List;

/**
 * Base JPA das locations Community.
 *
 * <p>O Community mantem apenas identificacao, tipo funcional e endereco
 * geografico simples. Caracteristicas dinamicas, capacidade logistica por data,
 * GIS e demais estruturas de visualizacao/otimizacao permanecem no
 * Enterprise.</p>
 */
@Data
@MappedSuperclass
public class LocationAbstract {

    /**
     * Tipos funcionais de location usados em todo o fluxo de supply.
     * O novo tipo de transbordo se comporta como uma location interna na maior
     * parte da malha, mas será tratado de forma distinta nas rotinas fiscais.
     */
    public enum TipoLocation {
        @JsonProperty("Internal") INTERNA,
        @JsonProperty("End Client") CLIENTE_FINAL, // sempre primeiro low level code. pedidos/vendas para clientes finais são considerados sell-out e portanto passíveis de forecast
        @JsonProperty("Distributor") DISTRIBUIDOR, // tratado como cliente final nos fluxos Community quando nao houver recorte Enterprise especifico
        @JsonProperty("Supplier") FORNECEDOR, // qualquer material com linha transporte outbound poderá ser produzido mesmo sem roteiro
        @JsonProperty("Commercial Region") REGIAO_COMERCIAL, // tipicamente usado para representar regiões que consolidam diferentes clientes
        @JsonProperty("Transshipment Point") PONTO_TRANSBORDO;
    }

    @Enumerated(EnumType.STRING)
    protected TipoLocation tipoLocation;

    /** Instalação física opcional. A ausência mantém o ícone genérico do papel funcional. */
    @Enumerated(EnumType.STRING)
    protected FacilityType facilityType;

    /** Classifica a infraestrutura física sem alterar o papel da localidade no planejamento. */
    public enum FacilityType {
        @JsonProperty("Factory") FACTORY(false),
        @JsonProperty("Distribution Center") DISTRIBUTION_CENTER(false),
        @JsonProperty("Warehouse") WAREHOUSE(false),
        @JsonProperty("Retail Store") RETAIL_STORE(false),
        @JsonProperty("Seaport") SEAPORT(true),
        @JsonProperty("River Port") RIVER_PORT(true),
        @JsonProperty("Airport") AIRPORT(true),
        @JsonProperty("Railway Terminal") RAILWAY_TERMINAL(true),
        @JsonProperty("Multimodal Terminal") MULTIMODAL_TERMINAL(true);

        private final boolean terminal;

        FacilityType(boolean terminal) {

            this.terminal = terminal;

        }

        /** Uma instalação interna pode operar seu próprio terminal. Regiões são agregações. */
        public boolean accepts(TipoLocation locationType) {

            return switch (locationType == null ? TipoLocation.INTERNA : locationType) {
                case INTERNA -> true;
                case CLIENTE_FINAL, DISTRIBUIDOR, FORNECEDOR -> !terminal;
                case PONTO_TRANSBORDO -> terminal;
                case REGIAO_COMERCIAL -> false;
            };

        }

        /** Mesmos nomes externos para arquivos, mensagens de validação e contratos MCP. */
        public static List<String> allowedNames(TipoLocation locationType) {

            return Arrays.stream(values())
                    .filter(facility -> facility.accepts(locationType))
                    .map(MetodosUtilidade::getValorJsonPropertyDeEnum)
                    .toList();

        }

        /** Valida o par final após resolver campos ignorados ou herdados da própria localidade. */
        public static void validate(String id, TipoLocation locationType, FacilityType facilityType) {

            if (facilityType == null || facilityType.accepts(locationType)) {
                return;
            }

            List<String> allowed = allowedNames(locationType);
            throw new IllegalArgumentException("Location " + id + " has incompatible facilityType '"
                    + MetodosUtilidade.getValorJsonPropertyDeEnum(facilityType) + "' for locationType '"
                    + MetodosUtilidade.getValorJsonPropertyDeEnum(locationType) + "'. "
                    + (allowed.isEmpty() ? "Leave facilityType empty."
                    : "Leave facilityType empty or choose one of " + String.join(", ", allowed) + "."));

        }
    }

    protected String descricao;

    @Column(length = 50)
    protected String pais;
    @Column(length = 50)
    protected String estado;
    protected String cidade;

    protected Double latitude;
    protected Double longitude;

    public TipoLocation getTipoLocation() {
        return (tipoLocation == null) ? TipoLocation.INTERNA : tipoLocation;
    }

    public TipoLocation getTipoLocationCadastrada() {
        return tipoLocation;
    }

}
