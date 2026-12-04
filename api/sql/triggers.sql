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
