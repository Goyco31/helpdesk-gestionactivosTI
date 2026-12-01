import { useEffect, useState } from 'react'
import api, { correoActual, mensajeError } from '../api/cliente'
import { useCatalogo } from '../api/catalogos'
import './GestionarRoles.css'

const permisos = [
  { funcion: 'Crear y consultar tickets', usr: true, sop: true, adm: true },
  { funcion: 'Gestionar inventario y activos', usr: false, sop: true, adm: true },
  { funcion: 'Generar actas y trazabilidad', usr: false, sop: true, adm: true },
  { funcion: 'Registrar usuarios', usr: false, sop: false, adm: true },
  { funcion: 'Gestionar roles y reportes', usr: false, sop: false, adm: true },
  { funcion: 'Editar y desactivar cuentas', usr: false, sop: false, adm: true },
  { funcion: 'Mantener catálogos y ver auditoría', usr: false, sop: false, adm: true },
]

/** Opciones de un catálogo; incluye el valor actual aunque esté desactivado, para no perderlo al editar. */
function opciones(items, actual) {
  return actual && !items.includes(actual) ? [actual, ...items] : items
}

/** Formulario de edición de una cuenta (datos personales y de trabajo). */
function EditarUsuario({ id, onCerrar, onGuardado }) {
  const [form, setForm] = useState(null)
  const [error, setError] = useState(null)
  const [guardando, setGuardando] = useState(false)
  const { items: areas } = useCatalogo('areas')
  const { items: sedes } = useCatalogo('sedes')
  const { items: sociedades } = useCatalogo('sociedades')

  useEffect(() => {
    api.get(`/api/usuarios/${id}`)
      .then((res) => setForm(res.data))
      .catch((err) => setError(mensajeError(err, 'No se pudieron cargar los datos del usuario.')))
  }, [id])

  const cambiar = (campo) => (e) => setForm({ ...form, [campo]: e.target.value })

  async function guardar(e) {
    e.preventDefault()
    setGuardando(true)
    try {
      const { nombres, apellidos, dni, cargo, celular, area, sede, sociedad } = form
      const { data } = await api.put(`/api/usuarios/${id}`, { nombres, apellidos, dni, cargo, celular, area, sede, sociedad })
      onGuardado(data)
    } catch (err) {
      alert(mensajeError(err, 'No se pudieron guardar los cambios.'))
    } finally {
      setGuardando(false)
    }
  }

  return (
    <div className="gr-overlay" onClick={onCerrar}>
      <form className="gr-modal" onClick={(e) => e.stopPropagation()} onSubmit={guardar}>
        <div className="gr-modal-head">
          <h3>Editar usuario</h3>
          <button type="button" className="gr-cerrar" onClick={onCerrar} aria-label="Cerrar">×</button>
        </div>
        {error && <p className="gr-error">{error}</p>}
        {!form && !error && <p className="gr-item-correo">Cargando...</p>}
        {form && (
          <>
            <p className="gr-modal-correo">{form.correo} · {form.rol}{form.activosAsignados > 0 ? ` · ${form.activosAsignados} activo(s) asignado(s)` : ''}</p>
            <div className="gr-form">
              <label>Nombres<input value={form.nombres} onChange={cambiar('nombres')} maxLength={100} required /></label>
              <label>Apellidos<input value={form.apellidos} onChange={cambiar('apellidos')} maxLength={100} required /></label>
              <label>DNI<input value={form.dni || ''} onChange={cambiar('dni')} inputMode="numeric" pattern="[0-9]{8}" maxLength={8} required title="8 dígitos" /></label>
              <label>Celular<input value={form.celular || ''} onChange={cambiar('celular')} maxLength={20} /></label>
              <label className="gr-form-ancho">Cargo<input value={form.cargo || ''} onChange={cambiar('cargo')} maxLength={100} /></label>
              <label>Área
                <select value={form.area || ''} onChange={cambiar('area')} required>
                  <option value="" disabled>Selecciona</option>
                  {opciones(areas, form.area).map((x) => <option key={x} value={x}>{x}</option>)}
                </select>
              </label>
              <label>Sede
                <select value={form.sede || ''} onChange={cambiar('sede')} required>
                  <option value="" disabled>Selecciona</option>
                  {opciones(sedes, form.sede).map((x) => <option key={x} value={x}>{x}</option>)}
                </select>
              </label>
              <label className="gr-form-ancho">Sociedad
                <select value={form.sociedad || ''} onChange={cambiar('sociedad')} required>
                  <option value="" disabled>Selecciona</option>
                  {opciones(sociedades, form.sociedad).map((x) => <option key={x} value={x}>{x}</option>)}
                </select>
              </label>
            </div>
            <p className="gr-nota">El correo es el usuario de inicio de sesión y no se modifica. El rol se cambia desde la lista.</p>
            <div className="gr-modal-acciones">
              <button type="button" className="gr-btn" onClick={onCerrar}>Cancelar</button>
              <button type="submit" className="gr-btn gr-btn-primario" disabled={guardando}>{guardando ? 'Guardando…' : 'Guardar cambios'}</button>
            </div>
          </>
        )}
      </form>
    </div>
  )
}

function iniciales(nombre) {
  return nombre.split(' ').filter(Boolean).map((p) => p[0]).slice(0, 2).join('').toUpperCase()
}

function GestionarRoles() {
  const [usuarios, setUsuarios] = useState([])
  const [busqueda, setBusqueda] = useState('')
  const [cargando, setCargando] = useState(true)
  const [error, setError] = useState(null)
  const [guardandoId, setGuardandoId] = useState(null)
  const [editandoId, setEditandoId] = useState(null)
  const miCorreo = correoActual()

  useEffect(() => {
    // Usuarios reales registrados en PostgreSQL (también las cuentas desactivadas)
    api.get('/api/usuarios', { params: { incluirInactivos: true } })
      .then((res) => setUsuarios(res.data))
      .catch((err) => setError(mensajeError(err, 'No se pudo cargar la lista de usuarios.')))
      .finally(() => setCargando(false))
  }, [])

  async function cambiarRol(usuario, nuevoRol) {
    if (!window.confirm(`¿Cambiar el rol de ${usuario.nombreCompleto} a ${nuevoRol}?`)) return
    setGuardandoId(usuario.id)
    try {
      // HU-14: el backend valida que no sea tu propia cuenta y que quede al menos un admin
      const { data } = await api.patch(`/api/usuarios/${usuario.id}/rol`, { rol: nuevoRol.toLowerCase() })
      setUsuarios((prev) => prev.map((u) => (u.id === data.id ? data : u)))
    } catch (err) {
      alert(mensajeError(err, 'No se pudo cambiar el rol.'))
    } finally {
      setGuardandoId(null)
    }
  }

  async function cambiarEstado(usuario) {
    const accion = usuario.activo ? 'desactivar' : 'activar'
    const aviso = usuario.activo ? '\n\nNo podrá iniciar sesión ni recibir activos. Su historial se conserva.' : ''
    if (!window.confirm(`¿${accion.charAt(0).toUpperCase() + accion.slice(1)} la cuenta de ${usuario.nombreCompleto}?${aviso}`)) return
    setGuardandoId(usuario.id)
    try {
      const { data } = await api.patch(`/api/usuarios/${usuario.id}/estado`, { activo: !usuario.activo })
      setUsuarios((prev) => prev.map((u) => (u.id === data.id ? data : u)))
    } catch (err) {
      alert(mensajeError(err, `No se pudo ${accion} la cuenta.`))
    } finally {
      setGuardandoId(null)
    }
  }

  function guardado(detalle) {
    setUsuarios((prev) => prev.map((u) => (u.id === detalle.id
      ? { ...u, nombreCompleto: `${detalle.nombres} ${detalle.apellidos}`, area: detalle.area, sede: detalle.sede, sociedad: detalle.sociedad }
      : u)))
    setEditandoId(null)
  }

  const texto = busqueda.toLowerCase()
  const usuariosFiltrados = usuarios.filter(
    (u) =>
      u.nombreCompleto.toLowerCase().includes(texto) ||
      u.correo.toLowerCase().includes(texto)
  )

  return (
    <div className="gr-wrap">
      <div className="gr-eyebrow">Control de acceso</div>
      <h1>Gestionar usuarios, roles y permisos</h1>
      <p className="gr-subtitle">Edita los datos de cada cuenta, cambia su rol o desactívala, y consulta los permisos heredados.</p>

      <div className="gr-layout">
        <div className="gr-card">
          <div className="gr-card-head">
            <div>
              <h3>Usuarios del sistema</h3>
              <span>{cargando ? 'Cargando...' : `${usuarios.length} cuentas registradas · ${usuarios.filter((u) => !u.activo).length} desactivadas`}</span>
            </div>
            <input
              type="text"
              placeholder="Buscar usuario..."
              value={busqueda}
              onChange={(e) => setBusqueda(e.target.value)}
            />
          </div>

          <div className="gr-lista">
            {error && <div className="gr-item-correo">{error}</div>}
            {!cargando && !error && usuariosFiltrados.length === 0 && (
              <div className="gr-item-correo">No se encontraron usuarios.</div>
            )}
            {usuariosFiltrados.map((u) => {
              const esYo = miCorreo && u.correo.toLowerCase() === miCorreo.toLowerCase()
              const detalle = [u.area, u.sede].filter(Boolean).join(' · ')
              return (
                <div key={u.id} className={`gr-item${u.activo ? '' : ' gr-item-inactivo'}`}>
                  <div className="gr-avatar">{iniciales(u.nombreCompleto)}</div>
                  <div className="gr-item-info">
                    <div className="gr-item-nombre">
                      {u.nombreCompleto}{esYo ? ' (tú)' : ''}
                      {!u.activo && <span className="gr-badge-inactivo">Desactivada</span>}
                    </div>
                    <div className="gr-item-correo">{u.correo}{detalle ? ` · ${detalle}` : ''}</div>
                  </div>
                  <div className="gr-item-acciones">
                    <select
                      value={u.rol}
                      onChange={(e) => cambiarRol(u, e.target.value)}
                      disabled={esYo || !u.activo || guardandoId === u.id}
                      title={esYo ? 'No puedes cambiar tu propio rol' : ''}
                    >
                      <option value="Usuario">Usuario</option>
                      <option value="Soporte">Soporte</option>
                      <option value="Admin">Admin</option>
                    </select>
                    <button className="gr-btn" onClick={() => setEditandoId(u.id)} disabled={guardandoId === u.id}>Editar</button>
                    <button
                      className={`gr-btn ${u.activo ? 'gr-btn-peligro' : 'gr-btn-ok'}`}
                      onClick={() => cambiarEstado(u)}
                      disabled={esYo || guardandoId === u.id}
                      title={esYo ? 'No puedes desactivar tu propia cuenta' : ''}
                    >
                      {u.activo ? 'Desactivar' : 'Activar'}
                    </button>
                  </div>
                </div>
              )
            })}
          </div>
        </div>

        <div className="gr-card">
          <h3>Matriz de permisos</h3>
          <span className="gr-matriz-sub">Administrador hereda todos los permisos de Soporte.</span>

          <table className="gr-table">
            <thead>
              <tr>
                <th>Función</th>
                <th>Usr.</th>
                <th>Sop.</th>
                <th>Adm.</th>
              </tr>
            </thead>
            <tbody>
              {permisos.map((p) => (
                <tr key={p.funcion}>
                  <td>{p.funcion}</td>
                  <td className={p.usr ? 'gr-si' : 'gr-no'}>{p.usr ? '✓' : '—'}</td>
                  <td className={p.sop ? 'gr-si' : 'gr-no'}>{p.sop ? '✓' : '—'}</td>
                  <td className={p.adm ? 'gr-si' : 'gr-no'}>{p.adm ? '✓' : '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {editandoId && <EditarUsuario id={editandoId} onCerrar={() => setEditandoId(null)} onGuardado={guardado} />}
    </div>
  )
}

export default GestionarRoles