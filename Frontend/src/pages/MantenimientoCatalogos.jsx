import { useEffect, useState } from 'react'
import api, { mensajeError } from '../api/cliente'
import './MantenimientoCatalogos.css'

const TIPOS = [
  { clave: 'areas', titulo: 'Áreas', singular: 'área', ejemplo: 'Ej.: Recursos Humanos' },
  { clave: 'sedes', titulo: 'Sedes', singular: 'sede', ejemplo: 'Ej.: Sede Arequipa' },
  { clave: 'sociedades', titulo: 'Sociedades', singular: 'sociedad', ejemplo: 'Ej.: Terpel Perú' },
  { clave: 'categorias', titulo: 'Categorías de activo', singular: 'categoría', ejemplo: 'Ej.: Tablet' },
]

function MantenimientoCatalogos() {
  const [tipo, setTipo] = useState(TIPOS[0])
  const [items, setItems] = useState([])
  const [cargando, setCargando] = useState(true)
  const [error, setError] = useState(null)
  const [nuevo, setNuevo] = useState('')
  const [editando, setEditando] = useState(null)   // { id, nombre }
  const [guardando, setGuardando] = useState(false)

  useEffect(() => {
    let vigente = true
    api.get(`/api/admin/catalogos/${tipo.clave}`)
      .then((res) => { if (vigente) { setItems(res.data); setError(null) } })
      .catch((err) => { if (vigente) setError(mensajeError(err, 'No se pudo cargar el catálogo.')) })
      .finally(() => { if (vigente) setCargando(false) })
    return () => { vigente = false }
  }, [tipo])

  function cambiarTipo(t) {
    if (t.clave === tipo.clave) return
    setCargando(true)
    setEditando(null)
    setNuevo('')
    setTipo(t)
  }

  function reemplazar(item) {
    setItems((prev) => {
      const existe = prev.some((i) => i.id === item.id)
      const lista = existe ? prev.map((i) => (i.id === item.id ? item : i)) : [...prev, item]
      return lista.sort((a, b) => a.nombre.localeCompare(b.nombre, 'es'))
    })
  }

  async function crear(e) {
    e.preventDefault()
    if (!nuevo.trim()) return
    setGuardando(true)
    try {
      const { data } = await api.post(`/api/admin/catalogos/${tipo.clave}`, { nombre: nuevo })
      reemplazar(data)
      setNuevo('')
    } catch (err) {
      alert(mensajeError(err, `No se pudo crear la ${tipo.singular}.`))
    } finally {
      setGuardando(false)
    }
  }

  async function guardarNombre() {
    setGuardando(true)
    try {
      const { data } = await api.put(`/api/admin/catalogos/${tipo.clave}/${editando.id}`, { nombre: editando.nombre })
      reemplazar(data)
      setEditando(null)
    } catch (err) {
      alert(mensajeError(err, 'No se pudo guardar el cambio.'))
    } finally {
      setGuardando(false)
    }
  }

  async function cambiarEstado(item) {
    const accion = item.activo ? 'desactivar' : 'activar'
    const aviso = item.activo && item.enUso > 0
      ? `\n\nLos ${item.enUso} registros que ya la usan la conservan; solo dejará de ofrecerse para registros nuevos.`
      : ''
    if (!window.confirm(`¿${accion.charAt(0).toUpperCase() + accion.slice(1)} «${item.nombre}»?${aviso}`)) return
    setGuardando(true)
    try {
      const { data } = await api.patch(`/api/admin/catalogos/${tipo.clave}/${item.id}/estado`, { activo: !item.activo })
      reemplazar(data)
    } catch (err) {
      alert(mensajeError(err, `No se pudo ${accion}.`))
    } finally {
      setGuardando(false)
    }
  }

  const activos = items.filter((i) => i.activo).length

  return (
    <div className="mc-wrap">
      <div className="mc-eyebrow">Mantenimiento</div>
      <h1>Catálogos del sistema</h1>
      <p className="mc-subtitle">
        Crea, renombra, activa o desactiva los valores que se eligen en los formularios. Los valores no se borran:
        al desactivarlos dejan de ofrecerse, pero los activos y usuarios que ya los usan los conservan.
      </p>

      <div className="mc-tabs">
        {TIPOS.map((t) => (
          <button key={t.clave} className={`mc-tab${t.clave === tipo.clave ? ' active' : ''}`} onClick={() => cambiarTipo(t)}>
            {t.titulo}
          </button>
        ))}
      </div>

      <div className="mc-card">
        <form className="mc-nuevo" onSubmit={crear}>
          <input
            type="text"
            value={nuevo}
            maxLength={tipo.clave === 'sociedades' ? 100 : 50}
            placeholder={`Nueva ${tipo.singular} · ${tipo.ejemplo}`}
            onChange={(e) => setNuevo(e.target.value)}
          />
          <button type="submit" className="mc-btn mc-btn-primario" disabled={guardando || !nuevo.trim()}>Agregar</button>
          <span className="mc-resumen">{items.length} registradas · {activos} activas</span>
        </form>

        <table className="mc-table">
          <thead>
            <tr>
              <th>Nombre</th>
              <th>En uso</th>
              <th>Estado</th>
              <th className="mc-acciones-th">Acciones</th>
            </tr>
          </thead>
          <tbody>
            {!cargando && !error && items.map((i) => (
              <tr key={i.id} className={i.activo ? '' : 'mc-inactivo'}>
                <td>
                  {editando?.id === i.id ? (
                    <input
                      className="mc-editar"
                      autoFocus
                      value={editando.nombre}
                      maxLength={tipo.clave === 'sociedades' ? 100 : 50}
                      onChange={(e) => setEditando({ ...editando, nombre: e.target.value })}
                      onKeyDown={(e) => { if (e.key === 'Enter') guardarNombre(); if (e.key === 'Escape') setEditando(null) }}
                    />
                  ) : i.nombre}
                </td>
                <td className="mc-uso">{i.enUso} {i.enUso === 1 ? 'registro' : 'registros'}</td>
                <td><span className={`mc-badge ${i.activo ? 'mc-activo' : 'mc-desactivado'}`}>{i.activo ? 'Activo' : 'Desactivado'}</span></td>
                <td className="mc-acciones">
                  {editando?.id === i.id ? (
                    <>
                      <button className="mc-btn mc-btn-primario" onClick={guardarNombre} disabled={guardando}>Guardar</button>
                      <button className="mc-btn" onClick={() => setEditando(null)}>Cancelar</button>
                    </>
                  ) : (
                    <>
                      <button className="mc-btn" onClick={() => setEditando({ id: i.id, nombre: i.nombre })} disabled={guardando}>Renombrar</button>
                      <button className={`mc-btn ${i.activo ? 'mc-btn-peligro' : 'mc-btn-ok'}`} onClick={() => cambiarEstado(i)} disabled={guardando}>
                        {i.activo ? 'Desactivar' : 'Activar'}
                      </button>
                    </>
                  )}
                </td>
              </tr>
            ))}
            {!cargando && !error && items.length === 0 && (
              <tr><td colSpan={4} className="mc-vacio">No hay valores registrados.</td></tr>
            )}
            {cargando && <tr><td colSpan={4} className="mc-vacio">Cargando...</td></tr>}
            {error && <tr><td colSpan={4} className="mc-vacio">{error}</td></tr>}
          </tbody>
        </table>
      </div>
    </div>
  )
}

export default MantenimientoCatalogos
