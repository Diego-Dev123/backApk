package com.appdiev.ApiRest.dto.address.mapper;


import com.appdiev.ApiRest.dto.address.AddressResponse;
import com.appdiev.ApiRest.models.Address;
import org.springframework.stereotype.Component;

@Component
public class AddressMapper {

    public AddressResponse toAddressResponse(Address address) {

        AddressResponse response = new AddressResponse();

        response.setId(address.getId());
        response.setAddress(address.getAddress());
        response.setNeighborhood(address.getNeighborhood());
        response.setDepartmentCode(address.getDepartmentCode());
        response.setDepartment(address.getDepartment());
        response.setMunicipalityCode(address.getMunicipalityCode());
        response.setMunicipality(address.getMunicipality());
        response.setLatitude(address.getLatitude());
        response.setLongitude(address.getLongitude());
        response.setIdUser(address.getUser().getId());
        response.setCreatedAt(address.getCreatedAT());
        response.setUpdatedAt(address.getUpdateAT());

        return response;
    }
}
