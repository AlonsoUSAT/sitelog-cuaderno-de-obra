-- =============================================================================
-- SiteLog v2 - Cuaderno de Obra digital
-- Esquema MySQL 8 (InnoDB). Orden de ejecución:
--   1) schema.sql        (este archivo: tablas + restricciones UNIQUE)
--   2) sql/triggers.sql  (triggers de inmutabilidad; ya se anexan al final de este archivo)
--   3) flask seed-db     (datos de demostración con sellos HMAC reales)
-- Estados del asiento (columna estado): REGISTRADO / OBSERVADO / CERRADO.
-- BORRADOR solo existe en el dispositivo (Room).
-- =============================================================================

CREATE DATABASE IF NOT EXISTS `sitelog_db` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE `sitelog_db`;

-- 1. usuarios -----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `usuarios` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `nombre` VARCHAR(120) NOT NULL,
    `correo` VARCHAR(120) NOT NULL UNIQUE,
    `password_hash` VARCHAR(255) NOT NULL,
    `rol` VARCHAR(50) NOT NULL,                 -- 'Residente', 'Supervisor', 'Administrador'
    `colegiatura` VARCHAR(50) NULL,
    `fcm_token` TEXT NULL,
    `activo` TINYINT(1) NOT NULL DEFAULT 1
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. obras (el punto de referencia solo centra el mapa; la geocerca vive en cada frente) --
CREATE TABLE IF NOT EXISTS `obras` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `codigo_contrato` VARCHAR(50) NOT NULL UNIQUE,
    `nombre` VARCHAR(150) NOT NULL,
    `lat_referencia` DOUBLE NOT NULL,
    `lon_referencia` DOUBLE NOT NULL,
    `ultimo_correlativo` INT NOT NULL DEFAULT 0,          -- contador oficial (SELECT ... FOR UPDATE)
    `plazo_absolucion_dias` INT NOT NULL DEFAULT 7,
    `estado` VARCHAR(50) NOT NULL DEFAULT 'En ejecución', -- En ejecución / Con observaciones / Paralizada / Concluida
    `id_residente` INT NULL,
    `id_supervisor` INT NULL,
    `id_administrador` INT NULL,                          -- Administrador Contractual que la registró
    FOREIGN KEY (`id_residente`) REFERENCES `usuarios`(`id`) ON DELETE SET NULL,
    FOREIGN KEY (`id_supervisor`) REFERENCES `usuarios`(`id`) ON DELETE SET NULL,
    FOREIGN KEY (`id_administrador`) REFERENCES `usuarios`(`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. frentes_obra (geocerca circular: centro + radio) ----------------------------
CREATE TABLE IF NOT EXISTS `frentes_obra` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `id_obra` INT NOT NULL,
    `nombre_sector` VARCHAR(100) NOT NULL,
    `latitud` DOUBLE NOT NULL,
    `longitud` DOUBLE NOT NULL,
    `radio_metros` DOUBLE NOT NULL DEFAULT 50.0,
    `activo` TINYINT(1) NOT NULL DEFAULT 1,
    FOREIGN KEY (`id_obra`) REFERENCES `obras`(`id`) ON DELETE CASCADE,
    INDEX `ix_frentes_obra_id_obra` (`id_obra`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. asientos_cuaderno -----------------------------------------------------------
CREATE TABLE IF NOT EXISTS `asientos_cuaderno` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `uuid_operacion` VARCHAR(64) NULL,
    `id_obra` INT NOT NULL,
    `id_frente` INT NOT NULL,
    `numero_correlativo` INT NOT NULL,                    -- asignado SOLO por el servidor
    `tipo` VARCHAR(50) NOT NULL,                          -- Consulta / Notificación / Instrucción / Solicitud de modificación
    `titulo` VARCHAR(150) NOT NULL,
    `descripcion` TEXT NOT NULL,
    `id_asiento_referencia` INT NULL,                     -- subsanación / corrección
    `lat_registro` DOUBLE NOT NULL,
    `lon_registro` DOUBLE NOT NULL,
    `precision_m` DOUBLE NOT NULL,
    `fecha_captura` DATETIME NOT NULL,                    -- del dispositivo (informativa)
    `fecha_registro` DATETIME NOT NULL,                   -- del servidor (oficial)
    `fecha_limite_absolucion` DATETIME NULL,
    `estado` ENUM('REGISTRADO', 'OBSERVADO', 'CERRADO') NOT NULL DEFAULT 'REGISTRADO',
    `tipo_cierre` VARCHAR(20) NULL,                       -- ABSOLUCION / CONFORMIDAD
    `fecha_formalizacion` DATETIME NULL,
    `hash_contenido` VARCHAR(64) NULL,                    -- SHA-256 del documento canónico
    `sello_hmac` VARCHAR(64) NULL,                        -- HMAC-SHA256(clave, token|hash)
    `token_verificacion` VARCHAR(64) NULL,                -- aleatorio de 128 bits (contenido del QR)
    `documento_sellado` LONGTEXT NULL,                    -- versión canónica sellada
    `id_usuario` INT NOT NULL,
    FOREIGN KEY (`id_obra`) REFERENCES `obras`(`id`) ON DELETE RESTRICT,
    FOREIGN KEY (`id_frente`) REFERENCES `frentes_obra`(`id`) ON DELETE RESTRICT,
    FOREIGN KEY (`id_asiento_referencia`) REFERENCES `asientos_cuaderno`(`id`) ON DELETE RESTRICT,
    FOREIGN KEY (`id_usuario`) REFERENCES `usuarios`(`id`) ON DELETE RESTRICT,
    UNIQUE KEY `uq_obra_correlativo` (`id_obra`, `numero_correlativo`),
    UNIQUE KEY `uq_asiento_uuid_operacion` (`uuid_operacion`),
    UNIQUE KEY `uq_asiento_token_verificacion` (`token_verificacion`),
    INDEX `ix_asientos_estado` (`estado`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. respuestas_asiento (absoluciones, observaciones y conformidades) -----------
CREATE TABLE IF NOT EXISTS `respuestas_asiento` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `id_asiento` INT NOT NULL,
    `id_usuario` INT NOT NULL,
    `tipo_respuesta` ENUM('ABSOLUCION', 'OBSERVACION', 'CONFORMIDAD') NOT NULL,
    `descripcion` TEXT NOT NULL,
    `fecha_respuesta` DATETIME NOT NULL,
    FOREIGN KEY (`id_asiento`) REFERENCES `asientos_cuaderno`(`id`) ON DELETE RESTRICT,
    FOREIGN KEY (`id_usuario`) REFERENCES `usuarios`(`id`) ON DELETE RESTRICT,
    INDEX `ix_respuestas_asiento` (`id_asiento`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 6. incidencias_obra --------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `incidencias_obra` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `uuid_operacion` VARCHAR(64) NULL,
    `id_asiento` INT NOT NULL,
    `tipo_incidencia` VARCHAR(100) NOT NULL,
    `descripcion` TEXT NOT NULL,
    `impacto_contractual` VARCHAR(255) NOT NULL DEFAULT 'Por evaluar',
    `impacto_evaluado` VARCHAR(255) NULL,          -- lo registra el Supervisor al resolverla
    `estado` ENUM('ABIERTA', 'EN_ATENCION', 'RESUELTA') NOT NULL DEFAULT 'ABIERTA',
    `fecha_registro` DATETIME NOT NULL,
    `id_usuario` INT NOT NULL,
    FOREIGN KEY (`id_asiento`) REFERENCES `asientos_cuaderno`(`id`) ON DELETE RESTRICT,
    FOREIGN KEY (`id_usuario`) REFERENCES `usuarios`(`id`) ON DELETE RESTRICT,
    UNIQUE KEY `uq_incidencia_uuid_operacion` (`uuid_operacion`),
    INDEX `ix_incidencias_asiento` (`id_asiento`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 7. evidencias (fotos con su huella SHA-256 calculada por el servidor) ----------
CREATE TABLE IF NOT EXISTS `evidencias` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `id_asiento` INT NOT NULL,
    `id_incidencia` INT NULL,
    `ruta_archivo` VARCHAR(255) NOT NULL,
    `hash_sha256` VARCHAR(64) NOT NULL,
    `tipo_mime` VARCHAR(100) NOT NULL,
    `tamano_bytes` INT NOT NULL,
    `fecha` DATETIME NOT NULL,
    FOREIGN KEY (`id_asiento`) REFERENCES `asientos_cuaderno`(`id`) ON DELETE RESTRICT,
    FOREIGN KEY (`id_incidencia`) REFERENCES `incidencias_obra`(`id`) ON DELETE RESTRICT,
    INDEX `ix_evidencias_asiento` (`id_asiento`),
    INDEX `ix_evidencias_incidencia` (`id_incidencia`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 8. historial_cambios (solo inserción) -------------------------------------------
CREATE TABLE IF NOT EXISTS `historial_cambios` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `id_asiento` INT NOT NULL,
    `estado_anterior` VARCHAR(50) NULL,
    `estado_nuevo` VARCHAR(50) NOT NULL,
    `comentario` TEXT NULL,
    `id_usuario` INT NOT NULL,
    `fecha` DATETIME NOT NULL,
    FOREIGN KEY (`id_asiento`) REFERENCES `asientos_cuaderno`(`id`) ON DELETE RESTRICT,
    FOREIGN KEY (`id_usuario`) REFERENCES `usuarios`(`id`) ON DELETE RESTRICT,
    INDEX `ix_historial_asiento` (`id_asiento`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 9. notificaciones_log ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `notificaciones_log` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `id_usuario` INT NOT NULL,
    `id_asiento` INT NULL,
    `tipo` VARCHAR(50) NOT NULL,
    `mensaje` TEXT NOT NULL,
    `fcm_result` TEXT NULL,
    `fecha` DATETIME NOT NULL,
    FOREIGN KEY (`id_usuario`) REFERENCES `usuarios`(`id`) ON DELETE CASCADE,
    FOREIGN KEY (`id_asiento`) REFERENCES `asientos_cuaderno`(`id`) ON DELETE SET NULL,
    INDEX `ix_notificaciones_usuario` (`id_usuario`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 9b. asignaciones_obra: historial de responsables (fecha_fin NULL = asignación vigente) ---------
-- Regla: un Residente o Supervisor solo está a cargo de UNA obra no concluida a la vez (la valida
-- la API); con este historial sigue viendo, en solo lectura, las obras en las que estuvo antes.
CREATE TABLE IF NOT EXISTS `asignaciones_obra` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `id_obra` INT NOT NULL,
    `id_usuario` INT NOT NULL,
    `rol` VARCHAR(20) NOT NULL,                           -- Residente / Supervisor / Administrador
    `fecha_inicio` DATETIME NOT NULL,
    `fecha_fin` DATETIME NULL,
    FOREIGN KEY (`id_obra`) REFERENCES `obras`(`id`) ON DELETE CASCADE,
    FOREIGN KEY (`id_usuario`) REFERENCES `usuarios`(`id`) ON DELETE CASCADE,
    INDEX `ix_asignaciones_obra` (`id_obra`),
    INDEX `ix_asignaciones_usuario` (`id_usuario`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 9c. historial_obra: cambios de estado de la obra (En ejecución, Paralizada, Concluida) con su motivo.
-- Solo inserción, igual que historial_cambios.
CREATE TABLE IF NOT EXISTS `historial_obra` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `id_obra` INT NOT NULL,
    `estado_anterior` VARCHAR(50) NOT NULL,
    `estado_nuevo` VARCHAR(50) NOT NULL,
    `comentario` TEXT NOT NULL,
    `id_usuario` INT NOT NULL,
    `fecha` DATETIME NOT NULL,
    FOREIGN KEY (`id_obra`) REFERENCES `obras`(`id`) ON DELETE CASCADE,
    FOREIGN KEY (`id_usuario`) REFERENCES `usuarios`(`id`),
    INDEX `ix_historial_obra_obra` (`id_obra`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 10. Triggers de inmutabilidad (copia de sql/triggers.sql) ----------------------------
-- =============================================================================
-- SiteLog v2 - Triggers de inmutabilidad (MySQL 8 / MariaDB 10.5+)
-- Reglas de inmutabilidad:
--   * Desde REGISTRADO el CONTENIDO del asiento no se puede modificar (ni por SQL directo).
--   * Desde CERRADO el asiento queda inmutable por completo (contenido, estado, sello y respuestas).
--   * historial_cambios, respuestas y evidencias son de solo inserción.
-- Ejecutar DESPUÉS de crear las tablas (schema.sql o `flask init-db`).
-- =============================================================================
DELIMITER $$

DROP TRIGGER IF EXISTS trg_asientos_bu$$
CREATE TRIGGER trg_asientos_bu BEFORE UPDATE ON asientos_cuaderno
FOR EACH ROW
BEGIN
    IF OLD.estado = 'CERRADO' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'SiteLog: asiento CERRADO, inmutable por completo';
    END IF;

    IF NOT (OLD.uuid_operacion <=> NEW.uuid_operacion)
       OR NOT (OLD.id_obra <=> NEW.id_obra)
       OR NOT (OLD.id_frente <=> NEW.id_frente)
       OR NOT (OLD.numero_correlativo <=> NEW.numero_correlativo)
       OR NOT (OLD.tipo <=> NEW.tipo)
       OR NOT (OLD.titulo <=> NEW.titulo)
       OR NOT (OLD.descripcion <=> NEW.descripcion)
       OR NOT (OLD.id_asiento_referencia <=> NEW.id_asiento_referencia)
       OR NOT (OLD.lat_registro <=> NEW.lat_registro)
       OR NOT (OLD.lon_registro <=> NEW.lon_registro)
       OR NOT (OLD.precision_m <=> NEW.precision_m)
       OR NOT (OLD.fecha_captura <=> NEW.fecha_captura)
       OR NOT (OLD.fecha_registro <=> NEW.fecha_registro)
       OR NOT (OLD.fecha_limite_absolucion <=> NEW.fecha_limite_absolucion)
       OR NOT (OLD.id_usuario <=> NEW.id_usuario) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'SiteLog: el contenido de un asiento REGISTRADO es inmutable';
    END IF;

    IF NEW.estado <> OLD.estado
       AND NOT ((OLD.estado = 'REGISTRADO' AND NEW.estado IN ('OBSERVADO', 'CERRADO'))
             OR (OLD.estado = 'OBSERVADO' AND NEW.estado = 'CERRADO')) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'SiteLog: transicion de estado no permitida';
    END IF;

    IF NEW.estado = 'CERRADO'
       AND (NEW.hash_contenido IS NULL OR NEW.sello_hmac IS NULL OR NEW.token_verificacion IS NULL
            OR NEW.tipo_cierre IS NULL) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'SiteLog: un asiento CERRADO exige sello, token y tipo_cierre';
    END IF;
END$$

DROP TRIGGER IF EXISTS trg_asientos_bd$$
CREATE TRIGGER trg_asientos_bd BEFORE DELETE ON asientos_cuaderno
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'SiteLog: los asientos del cuaderno no se eliminan';
END$$

-- historial_cambios: solo inserción --------------------------------------------
DROP TRIGGER IF EXISTS trg_historial_bu$$
CREATE TRIGGER trg_historial_bu BEFORE UPDATE ON historial_cambios
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'SiteLog: historial_cambios es de solo insercion';
END$$

DROP TRIGGER IF EXISTS trg_historial_bd$$
CREATE TRIGGER trg_historial_bd BEFORE DELETE ON historial_cambios
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'SiteLog: historial_cambios es de solo insercion';
END$$

-- respuestas_asiento: solo inserción, y no se agregan a asientos CERRADOS -------
DROP TRIGGER IF EXISTS trg_respuestas_bi$$
CREATE TRIGGER trg_respuestas_bi BEFORE INSERT ON respuestas_asiento
FOR EACH ROW
BEGIN
    IF (SELECT estado FROM asientos_cuaderno WHERE id = NEW.id_asiento) = 'CERRADO' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'SiteLog: no se agregan respuestas a un asiento CERRADO';
    END IF;
END$$

DROP TRIGGER IF EXISTS trg_respuestas_bu$$
CREATE TRIGGER trg_respuestas_bu BEFORE UPDATE ON respuestas_asiento
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'SiteLog: las respuestas no se modifican';
END$$

DROP TRIGGER IF EXISTS trg_respuestas_bd$$
CREATE TRIGGER trg_respuestas_bd BEFORE DELETE ON respuestas_asiento
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'SiteLog: las respuestas no se eliminan';
END$$

-- evidencias: solo inserción, y no se agregan a asientos CERRADOS ---------------
DROP TRIGGER IF EXISTS trg_evidencias_bi$$
CREATE TRIGGER trg_evidencias_bi BEFORE INSERT ON evidencias
FOR EACH ROW
BEGIN
    IF (SELECT estado FROM asientos_cuaderno WHERE id = NEW.id_asiento) = 'CERRADO' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'SiteLog: no se agregan evidencias a un asiento CERRADO';
    END IF;
END$$

DROP TRIGGER IF EXISTS trg_evidencias_bu$$
CREATE TRIGGER trg_evidencias_bu BEFORE UPDATE ON evidencias
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'SiteLog: las evidencias no se modifican';
END$$

DROP TRIGGER IF EXISTS trg_evidencias_bd$$
CREATE TRIGGER trg_evidencias_bd BEFORE DELETE ON evidencias
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'SiteLog: las evidencias no se eliminan';
END$$

-- incidencias_obra: contenido inmutable (solo cambia `estado`) ------------------
DROP TRIGGER IF EXISTS trg_incidencias_bi$$
CREATE TRIGGER trg_incidencias_bi BEFORE INSERT ON incidencias_obra
FOR EACH ROW
BEGIN
    IF (SELECT estado FROM asientos_cuaderno WHERE id = NEW.id_asiento) = 'CERRADO' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'SiteLog: no se agregan incidencias a un asiento CERRADO';
    END IF;
END$$

DROP TRIGGER IF EXISTS trg_incidencias_bu$$
CREATE TRIGGER trg_incidencias_bu BEFORE UPDATE ON incidencias_obra
FOR EACH ROW
BEGIN
    IF NOT (OLD.uuid_operacion <=> NEW.uuid_operacion)
       OR OLD.id_asiento <> NEW.id_asiento
       OR OLD.tipo_incidencia <> NEW.tipo_incidencia
       OR OLD.descripcion <> NEW.descripcion
       OR OLD.impacto_contractual <> NEW.impacto_contractual
       OR OLD.fecha_registro <> NEW.fecha_registro
       OR OLD.id_usuario <> NEW.id_usuario THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'SiteLog: el contenido de una incidencia es inmutable; solo cambia su estado';
    END IF;
END$$

DROP TRIGGER IF EXISTS trg_incidencias_bd$$
CREATE TRIGGER trg_incidencias_bd BEFORE DELETE ON incidencias_obra
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'SiteLog: las incidencias no se eliminan';
END$$

DELIMITER ;
