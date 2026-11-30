import { useEffect, useState } from 'react'
import api, { claseEstadoActivo, mensajeError } from '../api/cliente'
import { useCatalogo } from '../api/catalogos'
import Buscador from '../components/Buscador'
import './ConsultarInventario.css'

const filtros = ['Todos', 'por asignar', 'en uso', 'en préstamo', 'en mantenimiento', 'para donar', 'para baja']

function ConsultarInventario() {
  const [filtro, setFiltro] = useState('Todos')
  const [inventario, setInventario] = useState([])
  const [incluirBaja, setIncluirBaja] = useState(false)
  const [cargando, setCargando] = useState(true)
  const [error, setError] = useState(null)
  const [q, setQ] = useState('')
  const [categoria, setCategoria] = useState('')
  const [sede, setSede] = useState('')
  const { items: categorias } = useCatalogo('categorias')
  const { items: sedes } = useCatalogo('sedes')

  useEffect(() => {
    // RF04: inventario en tiempo real desde PostgreSQL (los "de baja" se ocultan por defecto).
    // La búsqueda se hace en el backend: código, marca, modelo, serie o colaborador.
    const params = { incluirBaja }
    if (q) params.q = q
    if (categoria) params.categoria = categoria
    if (sede) params.sede = sede
    let vigente = true
    api.get('/api/activos', { params })
      .then((res) => { if (vigente) { setInventario(res.data); setError(null) } })
      .catch((err) => { if (vigente) setError(mensajeError(err, 'No se pudo cargar el inventario.')) })
      .finally(() => { if (vigente) setCargando(false) })
    return () => { vigente = false }
  }, [incluirBaja, q, categoria, sede])

  function filtrar(cambio) {
    setCargando(true)
    cambio()
  }

  const opciones = incluirBaja ? [...filtros, 'de baja'] : filtros
  const filtrados = filtro === 'Todos' ? inventario : inventario.filter((a) => a.estado === filtro)

  return (
    <div className="ci-wrap">
      <h1>Consultar inventario</h1>
      <p className="ci-subtitle"><strong>RF04</strong> — Disponibilidad en tiempo real del inventario tecnológico.</p>

      <div className="bs-barra">
        <Buscador
          placeholder="Buscar por código, marca, modelo, serie o colaborador"
          buscando={cargando}
          onBuscar={(texto) => filtrar(() => setQ(texto))}
        />
        <select value={categoria} onChange={(e) => filtrar(() => setCategoria(e.target.value))} aria-label="Categoría">
          <option value="">Todas las categorías</option>
          {categorias.map((c) => <option key={c} value={c}>{c}</option>)}
        </select>
        <select value={sede} onChange={(e) => filtrar(() => setSede(e.target.value))} aria-label="Sede">
          <option value="">Todas las sedes</option>
          {sedes.map((s) => <option key={s} value={s}>{s}</option>)}
        </select>
        <span className="bs-resultados">{filtrados.length} resultado{filtrados.length === 1 ? '' : 's'}</span>
      </div>

      <div className="ci-filtros">
        {opciones.map((f) => (
          <button
            key={f}
            className={`ci-filtro${filtro === f ? ' active' : ''}`}
            onClick={() => setFiltro(f)}
          >
            {f === 'Todos' ? f : f.charAt(0).toUpperCase() + f.slice(1)}
            {f === 'Todos' && <span className="ci-count">{inventario.length}</span>}
          </button>
        ))}
        <label style={{ marginLeft: 'auto', display: 'flex', alignItems: 'center', gap: 6, fontSize: 13 }}>
          <input
            type="checkbox"
            checked={incluirBaja}
            onChange={(e) => { const v = e.target.checked; filtrar(() => { setIncluirBaja(v); setFiltro('Todos') }) }}
          />
          Mostrar dados de baja
        </label>
      </div>

      <div className="ci-card">
        <table className="ci-table">
          <thead>
            <tr>
              <th>Código</th>
              <th>Categoría</th>
              <th>Marca / Modelo</th>
              <th>Sede</th>
              <th>Asignado a</th>
              <th>Estado</th>
            </tr>
          </thead>
          <tbody>
            {!error && filtrados.map((a) => (
              <tr key={a.id}>
                <td className="ci-codigo">{a.codigoPatrimonial}</td>
                <td><span className="ci-tag">{a.categoria}</span></td>
                <td>{[a.marca, a.modelo].filter(Boolean).join(' ') || '—'}</td>
                <td>{a.sede || '—'}</td>
                <td>{a.usuarioActual || '—'}</td>
                <td><span className={`ci-badge estado-${claseEstadoActivo(a.estado)}`}>{a.estado}</span></td>
              </tr>
            ))}
            {!cargando && !error && filtrados.length === 0 && (
              <tr><td colSpan={6} className="ci-vacio">{q || categoria || sede ? 'No se encontraron activos con esos criterios.' : 'No hay activos en este estado.'}</td></tr>
            )}
            {cargando && inventario.length === 0 && <tr><td colSpan={6} className="ci-vacio">Cargando...</td></tr>}
            {error && <tr><td colSpan={6} className="ci-vacio">{error}</td></tr>}
          </tbody>
        </table>
      </div>
    </div>
  )
}

export default ConsultarInventario
