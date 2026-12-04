package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.Address;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AddressRepository extends JpaRepository<Address, Long> {


    List<Address> findByUserId (Long idUser);
}
