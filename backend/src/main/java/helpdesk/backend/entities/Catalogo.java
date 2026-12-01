package helpdesk.backend.entities;

/**
 * Valor de un catalogo que el administrador mantiene (area, sede, sociedad,
 * categoria de activo): tiene nombre unico y se activa o desactiva, nunca se borra.
 */
public interface Catalogo {
    Integer getId();

    String getNombre();

    void setNombre(String nombre);

    boolean isActivo();

    void setActivo(boolean activo);
}
