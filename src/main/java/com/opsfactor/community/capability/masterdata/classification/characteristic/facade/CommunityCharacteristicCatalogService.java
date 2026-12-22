package com.opsfactor.community.capability.masterdata.classification.characteristic.facade;

import com.opsfactor.community.capability.masterdata.classification.characteristic.domain.Caracteristica;
import com.opsfactor.community.capability.masterdata.classification.characteristic.domain.LocationCharacteristic;
import com.opsfactor.community.capability.masterdata.classification.characteristic.domain.MaterialCharacteristic;
import com.opsfactor.community.capability.masterdata.classification.characteristic.facade.dto.CaracteristicaLocationDTO;
import com.opsfactor.community.capability.masterdata.classification.characteristic.facade.dto.CaracteristicaProdutoDTO;
import com.opsfactor.community.capability.masterdata.classification.characteristic.facade.dto.TipoCaracteristicaDTO;
import com.opsfactor.community.capability.masterdata.classification.characteristic.repository.CaracteristicaLocationRepository;
import com.opsfactor.community.capability.masterdata.classification.characteristic.repository.CaracteristicaMaterialRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

/** Community implementation of the real material and location characteristic catalog. */
@Service
public class CommunityCharacteristicCatalogService implements CharacteristicCatalogService {

    /** Repository das caracteristicas de material publicadas no catalogo. */
    @Autowired
    private CaracteristicaMaterialRepository caracteristicaMaterialRepository;

    /** Repository das caracteristicas de location publicadas no catalogo. */
    @Autowired
    private CaracteristicaLocationRepository caracteristicaLocationRepository;

    @Override
    @Transactional(readOnly = true)
    public List<CaracteristicaProdutoDTO> getCaracteristicaProdutoDTOList() {

        return caracteristicaMaterialRepository.findAllWithValues().stream()
                .sorted(Comparator.comparing(MaterialCharacteristic::getId))
                .map(this::toMaterialDto)
                .toList();

    }

    @Override
    @Transactional(readOnly = true)
    public List<CaracteristicaLocationDTO> getCaracteristicaLocationDTOList() {

        return caracteristicaLocationRepository.findAllWithValues().stream()
                .sorted(Comparator.comparing(LocationCharacteristic::getId))
                .map(this::toLocationDto)
                .toList();

    }

    private CaracteristicaProdutoDTO toMaterialDto(MaterialCharacteristic materialCharacteristic) {

        CaracteristicaProdutoDTO dto = new CaracteristicaProdutoDTO();
        dto.caracteristicaId = materialCharacteristic.getId();
        dto.descricao = materialCharacteristic.getDescricao();
        dto.tipoCaracteristica = toTypeDto(materialCharacteristic.getTipoCaracteristica());
        dto.listaAtributos = materialCharacteristic.getValoresCaracteristica().stream().distinct().sorted().toList();
        return dto;

    }

    private CaracteristicaLocationDTO toLocationDto(LocationCharacteristic locationCharacteristic) {

        CaracteristicaLocationDTO dto = new CaracteristicaLocationDTO();
        dto.caracteristicaId = locationCharacteristic.getId();
        dto.descricao = locationCharacteristic.getDescricao();
        dto.tipoCaracteristica = toTypeDto(locationCharacteristic.getTipoCaracteristica());
        dto.listaAtributos = locationCharacteristic.getValoresCaracteristica().stream().distinct().sorted().toList();
        return dto;

    }

    private TipoCaracteristicaDTO toTypeDto(Caracteristica.TipoCaracteristica type) {

        return switch (type) {
            case BINARIO -> TipoCaracteristicaDTO.BINARIO;
            case NUMERICO -> TipoCaracteristicaDTO.NUMERICO;
            case CATEGORICO -> TipoCaracteristicaDTO.CATEGORICO;
        };

    }

}
