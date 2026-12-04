package com.appdiev.ApiRest.controllers;

import com.appdiev.ApiRest.dto.address.AddressResponse;
import com.appdiev.ApiRest.dto.address.CreateAddressRequest;
import com.appdiev.ApiRest.dto.address.UpdateAddressRequest;
import com.appdiev.ApiRest.exceptions.ForbiddenException;
import com.appdiev.ApiRest.dto.category.CategoryRespone;
import com.appdiev.ApiRest.dto.category.CreateCategoryRequest;
import com.appdiev.ApiRest.services.AddressService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/address")
public class AddressController {

    @Autowired
    private AddressService addressService;

    //crear
    @PostMapping
    public ResponseEntity<?> create(@RequestBody CreateAddressRequest request){
        try {
            AddressResponse response = addressService.create(request);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (ForbiddenException e) {
            return error(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                    "message", e.getMessage(),
                    "status", HttpStatus.NOT_FOUND.value()
            ));
        }
    }
    //editar
    @PutMapping("/{id}")
    public ResponseEntity<?> update (
            @PathVariable Long id,
            @RequestBody UpdateAddressRequest request
            ){
        try {
            AddressResponse response = addressService.update(id,request);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (ForbiddenException e) {
            return error(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                    "message", e.getMessage(),
                    "status", HttpStatus.NOT_FOUND.value()
            ));
        }
    }

    //obtener
    @GetMapping("/user/{idUser}")
    public ResponseEntity<?> finByUserId (@PathVariable Long idUser){
        try {
            List<AddressResponse> response = addressService.finByUserId(idUser);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (ForbiddenException e) {
            return error(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                    "message", e.getMessage(),
                    "status", HttpStatus.NOT_FOUND.value()
            ));
        }
    }

    //eliminar
    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete (@PathVariable Long id){
        try {
            addressService.delete(id);
            return ResponseEntity.ok(true);
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (ForbiddenException e) {
            return error(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                    "message", e.getMessage(),
                    "status", HttpStatus.NOT_FOUND.value()
            ));
        }
    }

    // datos inválidos (400) o recurso ajeno (403), con el mismo formato de error que el resto de la API
    private ResponseEntity<?> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of(
                "message", message,
                "status", status.value()
        ));
    }
}
