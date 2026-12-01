import { Outlet, useLocation, useNavigate, NavLink } from 'react-router-dom'
import { cerrarSesion, sesion } from '../api/cliente'
import './AdministradorLayout.css'

const navSections = [
  {
    titulo: 'Administración',
    items: [
      { to: 'registrar-usuario', label: 'Registrar usuario', icon: '+' },
      { to: 'gestionar-roles', label: 'Usuarios, roles y permisos', icon: '⚙' },
      { to: 'catalogos', label: 'Mantenimiento de catálogos', icon: '☰' },
      { to: 'reportes-inventario', label: 'Consultar reportes', icon: '▣' },
      { to: 'auditoria', label: 'Auditoría', icon: '◉' },
    ],
  },
  {
    titulo: 'Soporte TI (heredado)',
    items: [
      { to: 'gestionar-ticket', label: 'Gestionar ticket', icon: '▤' },
      { to: 'asignar-activo', label: 'Asignar activo', icon: '→' },
      { to: 'registrar-devolucion', label: 'Registrar devolución', icon: '↩' },
      { to: 'reasignar-activo', label: 'Reasignar activo', icon: '⇄' },
      { to: 'generar-acta', label: 'Generar acta', icon: '▦' },
      { to: 'registrar-activo', label: 'Registrar activo', icon: '+' },
      { to: 'editar-activo', label: 'Editar / dar de baja', icon: '✎' },
      { to: 'consultar-inventario', label: 'Consultar inventario', icon: '▤' },
      { to: 'historial-actas', label: 'Historial de actas', icon: '◷' },
    ],
  },
  {
    titulo: 'Soporte al usuario',
    items: [
      { to: 'ayuda', label: 'Ayuda', icon: '?' },
    ],
  },
]

function AdministradorLayout() {
  const { state, pathname } = useLocation()
  const navigate = useNavigate()
  // Si se recarga la página, el nombre y el rol se leen de la sesión guardada
  const usuario = state?.usuario || sesion().nombre || 'Usuario'
  const rol = state?.rol || sesion().rol || 'Administrador'

  const nombre = usuario.split('@')[0].replace(/[._]/g, ' ')
  const nombreCapital = nombre.replace(/\b\w/g, (l) => l.toUpperCase())

  const seccionActual = pathname.split('/').pop()
  const todosLosItems = navSections.flatMap((s) => s.items)
  const breadcrumb = seccionActual === 'inicio'
    ? 'Inicio'
    : todosLosItems.find((i) => i.to === seccionActual)?.label || 'Administración'

  function salir() {
    cerrarSesion(navigate)
  }

  return (
    <div className="al-shell">
      <aside className="al-sidebar">
        <div className="al-brand">
          <div className="al-logo">TI</div>
          <div>
            <div className="al-brand-title">{nombreCapital}</div>
            <div className="al-brand-sub">Administrador</div>
          </div>
        </div>

        <nav className="al-nav">
          <NavLink
            to="/administrador/inicio"
            state={{ usuario, rol }}
            className={({ isActive }) => `al-nav-item${isActive ? ' active' : ''}`}
          >
            <span className="al-nav-icon">⌂</span>
            Inicio
          </NavLink>
          {navSections.map((seccion) => (
            <div key={seccion.titulo} className="al-nav-section">
              <div className="al-nav-section-titulo">{seccion.titulo}</div>
              {seccion.items.map((item) => (
                <NavLink
                  key={item.to}
                  to={`/administrador/${item.to}`}
                  state={{ usuario, rol }}
                  className={({ isActive }) => `al-nav-item${isActive ? ' active' : ''}`}
                >
                  <span className="al-nav-icon">{item.icon}</span>
                  {item.label}
                </NavLink>
              ))}
            </div>
          ))}
        </nav>
      </aside>

      <div className="al-main">
        <header className="al-topbar">
          <div className="al-breadcrumb">Terpel Perú <span>›</span> {breadcrumb}</div>
          <div className="al-topbar-right">
            <span className="al-rol-badge">Admin</span>
            <button className="al-cerrar" onClick={salir}>Cerrar sesión</button>
          </div>
        </header>

        <div className="al-content">
          <Outlet context={{ usuario, rol }} />
        </div>
      </div>
    </div>
  )
}

export default AdministradorLayout