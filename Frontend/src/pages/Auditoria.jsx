import { Fragment, useEffect, useState } from 'react'
import api, { formatoFecha, mensajeError } from '../api/cliente'
import './Auditoria.css'

// Tablas auditadas por el trigger (V11) con un nombre legible
const TABLAS = {
  activo: 'Activos',
  usuario: 'Usuarios',
  ticket: 'Tickets',
  ticket_comentario: 'Comentarios de ticket',
  ticket_activo: 'Activos de ticket',
  movimiento: 'Movimientos',
  acta: 'Actas',
  acta_detalle: 'Detalle de actas',
  rol: 'Roles',
  area: 'Áreas',
  sede: 'Sedes',
  sociedad: 'Sociedades',
  categoria_activo: 'Categorías de activo',
  estado_activo: 'Estados de activo',
  tipo_item_acta: 'Tipos de ítem de acta',
}

const OPERACIONES = [
  { valor: '', texto: 'Todas' },
  { valor: 'INSERT', texto: 'Creación' },
  { valor: 'UPDATE', texto: 'Modificación' },
  { valor: 'DELETE', texto: 'Eliminación' },
]
const textoOperacion = { INSERT: 'Creación', UPDATE: 'Modificación', DELETE: 'Eliminación' }

const TAMANO = 25
const filtrosIniciales = { tabla: '', operacion: '', usuario: '', registroId: '', desde: '', hasta: '' }

function valor(v) {
  if (v === null || v === undefined) return '—'
  if (typeof v === 'object') return JSON.stringify(v)
  return String(v)
}

/** Detalle de un registro: cada campo con su valor anterior y nuevo; resalta lo que cambió. */
function Detalle({ registro }) {
  const antes = registro.datosAnteriores || {}
  const despues = registro.datosNuevos || {}
  const campos = [...new Set([...Object.keys(antes), ...Object.keys(despues)])]
  const cambiados = new Set(registro.camposModificados)
  const muestraAntes = registro.operacion !== 'INSERT'
  const muestraDespues = registro.operacion !== 'DELETE'

  return (
    <table className="au-detalle">
      <thead>
        <tr>
          <th>Campo</th>
          {muestraAntes && <th>Valor anterior</th>}
          {muestraDespues && <th>Valor nuevo</th>}
        </tr>
      </thead>
      <tbody>
        {campos.map((c) => (
          <tr key={c} className={cambiados.has(c) ? 'au-cambiado' : ''}>
            <td className="au-campo">{c}</td>
            {muestraAntes && <td>{valor(antes[c])}</td>}
            {muestraDespues && <td>{valor(despues[c])}</td>}
          </tr>
        ))}
      </tbody>
    </table>
  )
}

function Auditoria() {
  const [filtros, setFiltros] = useState(filtrosIniciales)
  const [aplicados, setAplicados] = useState(filtrosIniciales)
  const [pagina, setPagina] = useState(0)
  const [datos, setDatos] = useState(null)
  const [cargando, setCargando] = useState(true)
  const [error, setError] = useState(null)
  const [abierto, setAbierto] = useState(null)

  // Se vuelve a consultar cada vez que cambian los filtros aplicados o la página
  useEffect(() => {
    let vigente = true
    const params = { pagina, tamano: TAMANO }
    Object.entries(aplicados).forEach(([k, v]) => { if (v !== '') params[k] = v })
    api.get('/api/admin/auditoria', { params })
      .then((res) => { if (vigente) { setDatos(res.data); setError(null) } })
      .catch((err) => { if (vigente) setError(mensajeError(err, 'No se pudo cargar la auditoría.')) })
      .finally(() => { if (vigente) setCargando(false) })
    return () => { vigente = false }
  }, [aplicados, pagina])

  function irA(nuevaPagina, nuevosFiltros = aplicados) {
    setAbierto(null)
    setCargando(true)
    setPagina(nuevaPagina)
    setAplicados(nuevosFiltros)
  }

  function cambiar(campo, v) {
    setFiltros((f) => ({ ...f, [campo]: v }))
  }

  function buscar(e) {
    e.preventDefault()
    irA(0, { ...filtros })
  }

  function limpiar() {
    setFiltros(filtrosIniciales)
    irA(0, { ...filtrosIniciales })
  }

  const registros = datos?.registros || []
  const desde = datos && datos.total > 0 ? datos.pagina * TAMANO + 1 : 0
  const hasta = datos ? datos.pagina * TAMANO + registros.length : 0

  return (
    <div className="au-wrap">
      <h1>Auditoría de cambios</h1>
      <p className="au-subtitle">
        Cada creación, modificación o eliminación en la base de datos queda registrada por un <strong>trigger</strong> en
        la tabla <strong>auditoria</strong>, con el usuario, la IP y los valores anteriores y nuevos. Los registros no se pueden modificar ni borrar.
      </p>

      <form className="au-filtros" onSubmit={buscar}>
        <label>
          Tabla
          <select value={filtros.tabla} onChange={(e) => cambiar('tabla', e.target.value)}>
            <option value="">Todas</option>
            {Object.entries(TABLAS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
        </label>
        <label>
          Operación
          <select value={filtros.operacion} onChange={(e) => cambiar('operacion', e.target.value)}>
            {OPERACIONES.map((o) => <option key={o.valor} value={o.valor}>{o.texto}</option>)}
          </select>
        </label>
        <label>
          Usuario
          <input type="text" placeholder="correo o parte de él" value={filtros.usuario}
                 onChange={(e) => cambiar('usuario', e.target.value)} />
        </label>
        <label className="au-corto">
          N.° registro
          <input type="number" min="1" value={filtros.registroId}
                 onChange={(e) => cambiar('registroId', e.target.value)} />
        </label>
        <label>
          Desde
          <input type="date" value={filtros.desde} onChange={(e) => cambiar('desde', e.target.value)} />
        </label>
        <label>
          Hasta
          <input type="date" value={filtros.hasta} onChange={(e) => cambiar('hasta', e.target.value)} />
        </label>
        <div className="au-acciones">
          <button type="submit" className="au-btn au-btn-primario">Buscar</button>
          <button type="button" className="au-btn" onClick={limpiar}>Limpiar</button>
        </div>
      </form>

      <div className="au-card">
        <table className="au-table">
          <thead>
            <tr>
              <th>Fecha y hora</th>
              <th>Usuario</th>
              <th>Operación</th>
              <th>Tabla</th>
              <th>Registro</th>
              <th>Campos modificados</th>
              <th>IP</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {!cargando && !error && registros.map((r) => (
              <Fragment key={r.id}>
                <tr>
                  <td className="au-fecha">{formatoFecha(r.fecha, true)}</td>
                  <td>
                    {r.usuario
                      ? r.usuario
                      : <span className="au-directo" title="Cambio hecho directamente en la base de datos">BD: {r.usuarioBd}</span>}
                  </td>
                  <td><span className={`au-badge op-${r.operacion.toLowerCase()}`}>{textoOperacion[r.operacion]}</span></td>
                  <td>{TABLAS[r.tabla] || r.tabla}</td>
                  <td>#{r.registroId ?? '—'}</td>
                  <td className="au-campos">{r.camposModificados.length ? r.camposModificados.join(', ') : '—'}</td>
                  <td className="au-ip">{r.ip || '—'}</td>
                  <td>
                    <button className="au-btn" onClick={() => setAbierto(abierto === r.id ? null : r.id)}>
                      {abierto === r.id ? 'Ocultar' : 'Ver'}
                    </button>
                  </td>
                </tr>
                {abierto === r.id && (
                  <tr className="au-fila-detalle">
                    <td colSpan={8}><Detalle registro={r} /></td>
                  </tr>
                )}
              </Fragment>
            ))}
            {!cargando && !error && registros.length === 0 && (
              <tr><td colSpan={8} className="au-vacio">No hay registros de auditoría con esos filtros.</td></tr>
            )}
            {cargando && <tr><td colSpan={8} className="au-vacio">Cargando...</td></tr>}
            {error && <tr><td colSpan={8} className="au-vacio">{error}</td></tr>}
          </tbody>
        </table>
      </div>

      {datos && datos.total > 0 && (
        <div className="au-paginador">
          <span>Mostrando {desde}–{hasta} de {datos.total}</span>
          <div>
            <button className="au-btn" disabled={pagina === 0 || cargando} onClick={() => irA(pagina - 1)}>← Anterior</button>
            <span className="au-pagina">Página {datos.pagina + 1} de {datos.totalPaginas}</span>
            <button className="au-btn" disabled={pagina + 1 >= datos.totalPaginas || cargando} onClick={() => irA(pagina + 1)}>Siguiente →</button>
          </div>
        </div>
      )}
    </div>
  )
}

export default Auditoria
