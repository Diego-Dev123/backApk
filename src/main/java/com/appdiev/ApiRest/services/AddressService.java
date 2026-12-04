package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.dto.address.AddressResponse;
import com.appdiev.ApiRest.dto.address.CreateAddressRequest;
import com.appdiev.ApiRest.dto.address.UpdateAddressRequest;
import com.appdiev.ApiRest.dto.address.mapper.AddressMapper;
import com.appdiev.ApiRest.exceptions.ForbiddenException;
import com.appdiev.ApiRest.models.Address;
import com.appdiev.ApiRest.models.User;
import com.appdiev.ApiRest.repositories.AddressRepository;
import com.appdiev.ApiRest.repositories.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class AddressService {

    // Caja que contiene todo el territorio colombiano, incluido el archipiélago de San Andrés
    private static final double MIN_LAT = -4.3;
    private static final double MAX_LAT = 13.6;
    private static final double MIN_LNG = -82.0;
    private static final double MAX_LNG = -66.8;

    private static final Pattern DEPARTMENT_CODE = Pattern.compile("^\\d{2}$");
    private static final Pattern MUNICIPALITY_CODE = Pattern.compile("^\\d{5}$");
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}]");

    @Autowired
    private AddressRepository addressRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AddressMapper addressMapper;

    @Transactional
    public AddressResponse create(CreateAddressRequest request){
        User current = currentUser();
        // el dueño es siempre el usuario del token: no se puede crear una dirección a nombre de otro
        if (request.getIdUser() != null && !request.getIdUser().equals(current.getId())) {
            throw new ForbiddenException("No puedes crear direcciones para otro usuario");
        }
        User user = userRepository.findById(current.getId()).orElseThrow(
                () -> new RuntimeException("el usuario no existe")
        );
        Address address = new Address();
        address.setUser(user);
        applyFields(address, request.getAddress(), request.getNeighborhood(),
                request.getDepartmentCode(), request.getDepartment(),
                request.getMunicipalityCode(), request.getMunicipality(),
                request.getLatitude(), request.getLongitude());

        Address addressSaved = addressRepository.save(address);
        return addressMapper.toAddressResponse(addressSaved);

    }

    @Transactional
    public AddressResponse update(Long id,UpdateAddressRequest request){
        Address address = addressRepository.findById(id).orElseThrow(
                () -> new RuntimeException("La direccion no existe")
        );
        assertOwner(address);

        applyFields(address, request.getAddress(), request.getNeighborhood(),
                request.getDepartmentCode(), request.getDepartment(),
                request.getMunicipalityCode(), request.getMunicipality(),
                request.getLatitude(), request.getLongitude());

        Address UpdatedAddress = addressRepository.save(address);
        return addressMapper.toAddressResponse(UpdatedAddress);

    }

    @Transactional
    public List<AddressResponse> finByUserId (Long idUser){
        User current = currentUser();
        if (!current.getId().equals(idUser) && !isAdmin()) {
            throw new ForbiddenException("No puedes ver las direcciones de otro usuario");
        }
        List<Address> addresses = addressRepository.findByUserId(idUser);

        return  addresses.stream().map(addressMapper::toAddressResponse).collect(Collectors.toList());
    }

    @Transactional
    public void delete(Long id){
        Address address = addressRepository.findById(id).orElseThrow(
                () -> new RuntimeException("La direccion no existe")
        );
        assertOwner(address);
        addressRepository.delete(address);
    }

    // Valida y copia los datos de la dirección. Lanza IllegalArgumentException (HTTP 400) con un mensaje claro.
    private void applyFields(Address address, String text, String neighborhood,
                             String departmentCode, String department,
                             String municipalityCode, String municipality,
                             Double latitude, Double longitude) {

        String cleanAddress = clean(text);
        if (cleanAddress.isEmpty()) throw new IllegalArgumentException("La dirección es obligatoria");
        if (cleanAddress.length() > 255) throw new IllegalArgumentException("La dirección no puede superar 255 caracteres");

        String cleanNeighborhood = clean(neighborhood); // la columna es NOT NULL: sin barrio se guarda vacío
        if (cleanNeighborhood.length() > 255) throw new IllegalArgumentException("El barrio no puede superar 255 caracteres");

        String depCode = clean(departmentCode);
        String munCode = clean(municipalityCode);
        String depName = clean(department);
        String munName = clean(municipality);
        if (!DEPARTMENT_CODE.matcher(depCode).matches()) throw new IllegalArgumentException("Selecciona un departamento válido");
        if (!MUNICIPALITY_CODE.matcher(munCode).matches() || !munCode.startsWith(depCode)) {
            throw new IllegalArgumentException("Selecciona un municipio válido del departamento");
        }
        if (depName.isEmpty() || depName.length() > 100 || munName.isEmpty() || munName.length() > 100) {
            throw new IllegalArgumentException("Nombre de departamento o municipio inválido");
        }

        if (latitude == null || longitude == null) throw new IllegalArgumentException("Confirma la ubicación en el mapa");
        if (latitude.isNaN() || longitude.isNaN()
                || latitude < MIN_LAT || latitude > MAX_LAT
                || longitude < MIN_LNG || longitude > MAX_LNG) {
            throw new IllegalArgumentException("La ubicación debe estar en Colombia");
        }

        address.setAddress(cleanAddress);
        address.setNeighborhood(cleanNeighborhood);
        address.setDepartmentCode(depCode);
        address.setDepartment(depName);
        address.setMunicipalityCode(munCode);
        address.setMunicipality(munName);
        address.setLatitude(latitude);
        address.setLongitude(longitude);
    }

    private static String clean(String value) {
        if (value == null) return "";
        return CONTROL_CHARS.matcher(value).replaceAll(" ").replaceAll("\\s+", " ").trim();
    }

    private User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof User user)) {
            throw new ForbiddenException("Sesión no válida");
        }
        return user;
    }

    private boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }

    // solo el dueño (o un administrador) puede modificar o borrar una dirección
    private void assertOwner(Address address) {
        if (!address.getUser().getId().equals(currentUser().getId()) && !isAdmin()) {
            throw new ForbiddenException("Esta dirección no te pertenece");
        }
    }
}
