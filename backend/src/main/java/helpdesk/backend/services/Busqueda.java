package helpdesk.backend.services;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;

import java.util.Arrays;
import java.util.List;

/**
 * Utilidades de la busqueda por texto (inventario y tickets): coincidencia parcial,
 * sin distinguir mayusculas, sobre varios campos a la vez.
 */
final class Busqueda {

    static final char ESCAPE = '\\';

    private Busqueda() {}

    static boolean tieneTexto(String s) {
        return s != null && !s.isBlank();
    }

    /** "%texto%" en minusculas, escapando los comodines de LIKE (% y _) que escriba el usuario. */
    static String patron(String texto) {
        String limpio = texto.trim().toLowerCase()
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + limpio + "%";
    }

    /** Numero entero si el texto es un id ("15" o "#15"); null si no lo es. */
    static Integer comoId(String texto) {
        String t = texto.trim();
        if (t.startsWith("#")) t = t.substring(1);
        if (t.isEmpty() || t.length() > 9 || !t.chars().allMatch(Character::isDigit)) return null;
        return Integer.valueOf(t);
    }

    /** OR de "lower(campo) LIKE patron" para todos los campos indicados. */
    @SafeVarargs
    static Predicate algunCampoContiene(CriteriaBuilder cb, String patron, Expression<String>... campos) {
        List<Predicate> condiciones = Arrays.stream(campos)
                .map(c -> cb.like(cb.lower(c), patron, ESCAPE))
                .toList();
        return cb.or(condiciones.toArray(Predicate[]::new));
    }
}
