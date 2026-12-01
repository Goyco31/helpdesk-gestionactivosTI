package helpdesk.backend.dtos;

/** Valor de un catalogo en la pantalla de mantenimiento: con su estado y cuantos registros lo usan. */
public record CatalogoItem(Integer id, String nombre, boolean activo, long enUso) {}
