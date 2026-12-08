package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.repositories.UserRepository;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

// envía push con Firebase Cloud Messaging; sin credenciales solo deja un aviso en el log
@Service
public class PushNotificationService {

    private static final Logger log = LoggerFactory.getLogger(PushNotificationService.class);

    private final UserRepository userRepository;
    private final FirebaseMessaging messaging;

    public PushNotificationService(
            UserRepository userRepository,
            @Value("${firebase.credentials-path:}") String credentialsPath) {
        this.userRepository = userRepository;
        this.messaging = init(credentialsPath);
    }

    private FirebaseMessaging init(String credentialsPath) {
        if (credentialsPath == null || credentialsPath.isBlank() || !Files.exists(Path.of(credentialsPath))) {
            log.warn("Push desactivado: no existe el archivo de Firebase '{}'", credentialsPath);
            return null;
        }
        try {
            // devtools reinicia el contexto: se reutiliza la app si ya existe
            FirebaseApp app = FirebaseApp.getApps().isEmpty() ? null : FirebaseApp.getInstance();
            if (app == null) {
                try (InputStream in = new FileInputStream(credentialsPath)) {
                    FirebaseOptions options = FirebaseOptions.builder()
                            .setCredentials(GoogleCredentials.fromStream(in))
                            .build();
                    app = FirebaseApp.initializeApp(options);
                }
            }
            log.info("Push activado con Firebase");
            return FirebaseMessaging.getInstance(app);
        } catch (Exception e) {
            log.error("No se pudo iniciar Firebase: {}", e.getMessage());
            return null;
        }
    }

    // mensaje solo de datos: la app arma la notificación con el tono que eligió el usuario
    @Async
    public void send(Collection<String> tokens, String title, String body, Map<String, String> data) {
        if (messaging == null || tokens == null) return;
        Map<String, String> payload = new HashMap<>(data == null ? Map.of() : data);
        payload.put("title", title);
        payload.put("body", body);

        for (String token : tokens) {
            if (token == null || token.isBlank()) continue;
            Message message = Message.builder()
                    .setToken(token)
                    .putAllData(payload)
                    .setAndroidConfig(AndroidConfig.builder().setPriority(AndroidConfig.Priority.HIGH).build())
                    .build();
            try {
                messaging.send(message);
            } catch (FirebaseMessagingException e) {
                // token de una app desinstalada o reinstalada: se borra para no insistir
                if (e.getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED
                        || e.getMessagingErrorCode() == MessagingErrorCode.INVALID_ARGUMENT) {
                    userRepository.clearToken(token);
                }
                log.warn("Push no enviado: {}", e.getMessage());
            } catch (Exception e) {
                log.warn("Push no enviado: {}", e.getMessage());
            }
        }
    }
}
