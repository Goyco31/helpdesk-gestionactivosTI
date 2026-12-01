package helpdesk.backend.dtos;

/** Edicion de los datos de una cuenta. El correo (usuario de inicio de sesion) y el rol no se cambian aqui. */
public record UsuarioUpdateRequest(String nombres, String apellidos, String dni, String cargo, String celular,
                                   String area, String sede, String sociedad) {}
