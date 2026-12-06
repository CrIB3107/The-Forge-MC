package com.theforgemc.mineral;

import java.util.Map;

/**
 * Referencia a un rasgo especial declarado en la ficha de un mineral.
 * En esta fase solo se almacena; la lógica de los rasgos llega en la Fase 7.
 *
 * @param id                 identificador de la familia de rasgo (p. ej. DEFENSE_BONUS)
 * @param activationMinimum  % de participación en la mezcla desde el que empieza a activarse
 * @param fullPower          % de participación con el que alcanza su potencia máxima
 * @param params             resto de valores del rasgo (potencia, probabilidad, etc.)
 */
public record TraitRef(String id, double activationMinimum, double fullPower, Map<String, Object> params) {

    public double param(String key, double fallback) {
        Object value = params.get(key);
        return value instanceof Number number ? number.doubleValue() : fallback;
    }
}
