package helpdesk.backend.dtos;

import helpdesk.backend.entities.Usuario;

/** Datos completos de una cuenta para el formulario de edicion (solo ADMIN). */
public record UsuarioDetalle(Integer id, String nombres, String apellidos, String correo, String dni,
                             String cargo, String celular, String area, String sede, String sociedad,
                             String rol, boolean activo, long activosAsignados) {

    public static UsuarioDetalle de(Usuario u, long activosAsignados) {
        return new UsuarioDetalle(u.getId(), u.getNombres(), u.getApellidos(), u.getCorreo(), u.getDni(),
                u.getCargo(), u.getCelular(),
                u.getArea() == null ? null : u.getArea().getNombre(),
                u.getSede() == null ? null : u.getSede().getNombre(),
                u.getSociedad() == null ? null : u.getSociedad().getNombre(),
                u.getRol().getNombre(), u.isActivo(), activosAsignados);
    }
}
