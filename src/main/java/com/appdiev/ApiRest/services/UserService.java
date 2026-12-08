package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.utils.ImageStorage;

import com.appdiev.ApiRest.dto.role.RoleDTO;
import com.appdiev.ApiRest.dto.user.*;
import com.appdiev.ApiRest.dto.user.mapper.UserMapper;
import com.appdiev.ApiRest.models.Role;
import com.appdiev.ApiRest.models.User;
import com.appdiev.ApiRest.models.UserHasRoles;
import com.appdiev.ApiRest.repositories.RoleRepository;
import com.appdiev.ApiRest.repositories.UserHasRolesRespository;
import com.appdiev.ApiRest.repositories.UserRepository;
import com.appdiev.ApiRest.utils.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;

@Service //hola
public class UserService {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserHasRolesRespository userHasRolesRespository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private com.appdiev.ApiRest.repositories.ConsentRecordRepository consentRecordRepository;

    private static jakarta.servlet.http.HttpServletRequest currentRequest() {
        var attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        return attrs instanceof org.springframework.web.context.request.ServletRequestAttributes s ? s.getRequest() : null;
    }


    @Transactional
    public LoginResponse create(CreateUserRequest request) {
        if (userRepository.existsByEmail(request.email)) {
            throw new RuntimeException("correo ya registrado");
        }
        User user = new User();
        user.setName(request.name);
        user.setLastname(request.lastname);
        user.setPhone(request.phone);
        user.setEmail(request.email);

        if (request.password == null || request.password.length() < 6) {
            throw new RuntimeException("La contraseña debe tener al menos 6 caracteres");
        }
        String encriptedPassword = passwordEncoder.encode(request.password);
        user.setPassword(encriptedPassword);
        // registrarse implica aceptar la política de tratamiento de datos
        user.setPrivacyAcceptedAt(java.time.LocalDateTime.now());

    User savedUser = userRepository.save(user);
    Role clientRole = roleRepository.findById("CLIENT").orElseThrow(
            () -> new RuntimeException("el rol de cliente no existe  ")
    );

    UserHasRoles userHasRoles = new UserHasRoles(savedUser, clientRole);
    userHasRolesRespository.save(userHasRoles);

    com.appdiev.ApiRest.models.ConsentRecord consent = new com.appdiev.ApiRest.models.ConsentRecord();
    consent.setUserId(savedUser.getId());
    consent.setType("PRIVACY_POLICY");
    consent.setGranted(true);
    consent.setIp(SessionService.ipOf(currentRequest()));
    consentRecordRepository.save(consent);

    String token = jwtUtil.generateToken(user, sessionService.open(savedUser, currentRequest()));

    List<Role> roles = roleRepository.findAllByUsersHasRoles_User_Id(savedUser.getId());

    LoginResponse response = new LoginResponse();
    response.setToken("Bearer " + token);
    response.setUser(userMapper.toUserResponse(user,roles));

    return response;


    }

    @Transactional
    public LoginResponse login (LoginRequest request){
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new RuntimeException("email no valido"));

        if(!passwordEncoder.matches(request.getPassword(), user.getPassword())){
            throw new RuntimeException("passwwrod no valido ");
        }
        if (user.getDeletedAt() != null) {
            throw new RuntimeException("email no valido");
        }
        if (!user.isActive()) {
            throw new RuntimeException("Tu cuenta está desactivada. Escríbenos para reactivarla");
        }
        user.setLastLoginAt(java.time.LocalDateTime.now());

        String token = jwtUtil.generateToken(user, sessionService.open(user, currentRequest()));
        List<Role> roles = roleRepository.findAllByUsersHasRoles_User_Id(user.getId());

        LoginResponse response = new LoginResponse();
        response.setToken("Bearer " + token);
        response.setUser(userMapper.toUserResponse(user,roles));

        return response;

    }



    @Transactional
    public UserResponse findById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("email no valido"));

        List<Role> roles = roleRepository.findAllByUsersHasRoles_User_Id(user.getId());

        return userMapper.toUserResponse(user,roles);

    }

    //esto pa actualizar
    @Transactional
    public UserResponse update(Long id, UpdateUserRequest request) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("usuario no encontrado"));

        if (request.getName() != null) user.setName(request.getName());
        if (request.getLastname() != null) user.setLastname(request.getLastname());
        if (request.getPhone() != null) user.setPhone(request.getPhone());

        userRepository.save(user);

        List<Role> roles = roleRepository.findAllByUsersHasRoles_User_Id(user.getId());
        return userMapper.toUserResponse(user, roles);
    }



    //-------------------------------------------------------------------------------
    @Transactional
    public UserResponse updateUserImage(Long id, UpdateUserRequest request) throws IOException {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("email no valido"));

        //logica
        if (request.getName() != null){
            user.setName(request.getName());
        }
        if (request.getLastname() != null){
            user.setLastname(request.getLastname());
        }
        if (request.getPhone() != null){
            user.setPhone(request.getPhone());
        }

        if(request.getFile() != null && !request.getFile().isEmpty()){
            user.setImage(ImageStorage.save(request.getFile(), "users/" + user.getId()));
        }

        userRepository.save(user);



        List<Role> roles = roleRepository.findAllByUsersHasRoles_User_Id(user.getId());

        return userMapper.toUserResponse(user,roles);

    }


    public void delete(Long id) {
    }

    // guarda el token del celular para el usuario del JWT y se lo quita a otra cuenta que lo tuviera
    @Transactional
    public void saveNotificationToken(String token) {
        if (token == null || token.isBlank() || token.length() > 255) {
            throw new RuntimeException("Token no válido");
        }
        Long userId = currentUserId();
        userRepository.releaseTokenFromOthers(token, userId);
        userRepository.saveToken(userId, token);
    }

    @Transactional
    public void deleteNotificationToken(String token) {
        if (token == null || token.isBlank()) return;
        userRepository.clearTokenOfUser(currentUserId(), token);
    }

    private Long currentUserId() {
        var authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof User user)) {
            throw new RuntimeException("Sesión no válida");
        }
        return user.getId();
    }
}



