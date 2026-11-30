import { useEffect, useState } from 'react'
import {
  Bar, BarChart, CartesianGrid, Cell, Legend, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis,
} from 'recharts'
import api, { formatoFecha, mensajeError } from '../api/cliente'
import { useCatalogo } from '../api/catalogos'
import './ReportesInventario.css'

const periodos = [
  { valor: 7, texto: 'Últimos 7 días' },
  { valor: 30, texto: 'Últimos 30 días' },
  { valor: 90, texto: 'Últimos 90 días' },
  { valor: 365, texto: 'Último año' },
]

const textoTipo = {
  asignacion: 'Asignado', prestamo: 'Prestado', devolucion: 'Devuelto',
  reasignacion: 'Reasignado', cambio_estado: 'Cambio de estado',
}

function textoActividad(m) {
  const actas = m.actas.map((a) => a.codigo).join(', ')
  const partes = {
    asignacion: `${m.codigoPatrimonial} asignado a ${m.usuarioDestino}`,
    prestamo: `${m.codigoPatrimonial} prestado a ${m.usuarioDestino}`,
    devolucion: `${m.codigoPatrimonial} devuelto por ${m.usuarioOrigen} — estado: ${m.estadoNuevo}`,
    reasignacion: `${m.codigoPatrimonial} de ${m.usuarioOrigen} a ${m.usuarioDestino}`,
    cambio_estado: `${m.codigoPatrimonial}: ${m.estadoAnterior} → ${m.estadoNuevo}`,
  }
  return `${partes[m.tipo] || m.codigoPatrimonial} · Ticket #${m.ticketId}${actas ? ` · ${actas}` : ''}`
}

// Colores de los graficos (rojo Terpel, azul, verde, ambar, violeta, gris)
const COLORES = ['#e3192d', '#2f6fb0', '#1f9d8b', '#f59e0b', '#7c3aed', '#64748b', '#db2777', '#0e7490']

/** Descarga el reporte generado por la API (Excel o PDF) con los filtros de la pantalla. */
async function descargar(formato, sede, dias) {
  const res = await api.get(`/api/reportes/exportar/${formato}`, { params: { sede, dias }, responseType: 'blob' })
  const extension = formato === 'excel' ? 'xlsx' : 'pdf'
  const url = URL.createObjectURL(res.data)
  const a = document.createElement('a')
  a.href = url
  a.download = `reporte-inventario-${new Date().toISOString().slice(0, 10)}.${extension}`
  a.click()
  URL.revokeObjectURL(url)
}

function ReportesInventario() {
  const { items: sedes } = useCatalogo('sedes')
  const [sede, setSede] = useState('todas')
  const [dias, setDias] = useState(30)
  const [reporte, setReporte] = useState(null)
  const [error, setError] = useState(null)
  const [exportando, setExportando] = useState(null)
  const [errorExportar, setErrorExportar] = useState(null)

  async function exportar(formato) {
    setExportando(formato)
    setErrorExportar(null)
    try {
      await descargar(formato, sede, dias)
    } catch {
      setErrorExportar(`No se pudo generar el ${formato === 'excel' ? 'Excel' : 'PDF'}. Intenta de nuevo.`)
    } finally {
      setExportando(null)
    }
  }

  useEffect(() => {
    // Indicadores calculados desde los registros del sistema (observacion 4)
    api.get('/api/reportes/resumen', { params: { sede, dias } })
      .then((res) => { setReporte(res.data); setError(null) })
      .catch((err) => setError(mensajeError(err, 'No se pudo cargar el reporte.')))
  }, [sede, dias])

  const inv = reporte?.inventario
  const total = inv?.total || 0
  const pct = (n) => (total ? `${Math.round((n * 100) / total)}% del inventario` : '—')
  const stats = inv ? [
    { valor: inv.total, label: 'Activos registrados', sub: `+${inv.registradosEnPeriodo} en el periodo`, color: 'dark' },
    { valor: inv.asignados, label: 'Activos asignados', sub: pct(inv.asignados), color: 'blue' },
    { valor: inv.disponibles, label: 'Disponibles', sub: 'Listos para asignar', color: 'green' },
    { valor: inv.mantenimiento, label: 'En mantenimiento', sub: `${inv.paraDonarOBaja} para donar o baja`, color: 'orange' },
  ] : []
  const maxCategoria = Math.max(1, ...(reporte?.porCategoria || []).map((c) => c.cantidad))
  const periodoTexto = periodos.find((p) => p.valor === dias)?.texto

  return (
    <div className="ri-wrap">
      <div className="ri-header">
        <div>
          <div className="ri-eyebrow">Analítica</div>
          <h1>Reportes de inventarios</h1>
          <p>Consulta el estado, distribución y movimientos de los activos tecnológicos.</p>
        </div>
        <div className="ri-controls">
          <select value={sede} onChange={(e) => setSede(e.target.value)}>
            <option value="todas">Todas las sedes</option>
            {sedes.map((s) => <option key={s} value={s}>{s}</option>)}
          </select>
          <select value={dias} onChange={(e) => setDias(Number(e.target.value))}>
            {periodos.map((p) => <option key={p.valor} value={p.valor}>{p.texto}</option>)}
          </select>
          <button onClick={() => exportar('excel')} disabled={!reporte || exportando !== null}>
            {exportando === 'excel' ? 'Generando…' : 'Exportar Excel'}
          </button>
          <button className="ri-btn-pdf" onClick={() => exportar('pdf')} disabled={!reporte || exportando !== null}>
            {exportando === 'pdf' ? 'Generando…' : 'Exportar PDF'}
          </button>
        </div>
      </div>

      {errorExportar && <p className="ri-error">{errorExportar}</p>}
      {error && <p className="ri-vacio">{error}</p>}
      {!reporte && !error && <p className="ri-vacio">Cargando...</p>}

      {reporte && (
        <>
          <div className="ri-stats">
            {stats.map((s) => (
              <div key={s.label} className="ri-stat-card">
                <div className={`ri-stat-valor color-${s.color}`}>{s.valor}</div>
                <div className="ri-stat-label">{s.label}</div>
                <div className="ri-stat-sub">{s.sub}</div>
              </div>
            ))}
          </div>

          <div className="ri-layout">
            <div className="ri-card">
              <div className="ri-card-head">
                <div>
                  <h3>Distribución por categoría</h3>
                  <span>{sede === 'todas' ? 'Todas las sedes' : sede} · inventario actual</span>
                </div>
              </div>
              <div className="ri-barras">
                {reporte.porCategoria.length === 0 && <div className="ri-vacio">No hay activos registrados.</div>}
                {reporte.porCategoria.map((c) => (
                  <div key={c.nombre} className="ri-barra-row">
                    <div className="ri-barra-top">
                      <span>{c.nombre}</span>
                      <span>{c.cantidad}</span>
                    </div>
                    <div className="ri-barra-fondo">
                      <div className="ri-barra-fill" style={{ width: `${(c.cantidad / maxCategoria) * 100}%` }} />
                    </div>
                  </div>
                ))}
              </div>
            </div>

            <div className="ri-card">
              <h3>Actividad reciente</h3>
              <span className="ri-sub-gris">Movimientos del inventario · {periodoTexto}</span>
              <div className="ri-actividad">
                {reporte.actividad.length === 0 && <div className="ri-vacio">Sin movimientos en el periodo.</div>}
                {reporte.actividad.map((m) => (
                  <div key={m.id} className="ri-actividad-item">
                    <span className="ri-dot" />
                    <div>
                      <div className="ri-actividad-tipo">{textoTipo[m.tipo] || m.tipo}</div>
                      <div className="ri-actividad-texto">{textoActividad(m)}</div>
                      <div className="ri-actividad-fecha">{formatoFecha(m.fecha, true)}</div>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          </div>

          <div className="ri-graficos">
            <div className="ri-card">
              <h3>Activos por estado</h3>
              <span className="ri-sub-gris">Incluye los dados de baja</span>
              {reporte.porEstado.length === 0 ? <div className="ri-vacio">Sin datos.</div> : (
                <ResponsiveContainer width="100%" height={240}>
                  <PieChart>
                    <Pie data={reporte.porEstado} dataKey="cantidad" nameKey="nombre" innerRadius={52} outerRadius={84} paddingAngle={2}>
                      {reporte.porEstado.map((e, i) => <Cell key={e.nombre} fill={COLORES[i % COLORES.length]} />)}
                    </Pie>
                    <Tooltip formatter={(v) => [`${v} activos`, 'Cantidad']} />
                    <Legend iconType="circle" wrapperStyle={{ fontSize: 12 }} />
                  </PieChart>
                </ResponsiveContainer>
              )}
            </div>

            <div className="ri-card">
              <h3>Activos por sede</h3>
              <span className="ri-sub-gris">Inventario vigente</span>
              {reporte.porSede.length === 0 ? <div className="ri-vacio">Sin datos.</div> : (
                <ResponsiveContainer width="100%" height={240}>
                  <BarChart data={reporte.porSede} margin={{ top: 16, right: 8, left: -18, bottom: 0 }}>
                    <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#eef0f3" />
                    <XAxis dataKey="nombre" tick={{ fontSize: 11 }} interval={0} />
                    <YAxis allowDecimals={false} tick={{ fontSize: 11 }} />
                    <Tooltip formatter={(v) => [`${v} activos`, 'Cantidad']} />
                    <Bar dataKey="cantidad" fill="#2f6fb0" radius={[5, 5, 0, 0]} label={{ position: 'top', fontSize: 11 }} />
                  </BarChart>
                </ResponsiveContainer>
              )}
            </div>

            <div className="ri-card">
              <h3>Tickets por estado</h3>
              <span className="ri-sub-gris">{periodoTexto}</span>
              <ResponsiveContainer width="100%" height={240}>
                <BarChart data={Object.entries(reporte.tickets).map(([nombre, cantidad]) => ({ nombre, cantidad }))}
                          margin={{ top: 16, right: 8, left: -18, bottom: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#eef0f3" />
                  <XAxis dataKey="nombre" tick={{ fontSize: 11 }} interval={0} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11 }} />
                  <Tooltip formatter={(v) => [`${v} tickets`, 'Cantidad']} />
                  <Bar dataKey="cantidad" radius={[5, 5, 0, 0]} label={{ position: 'top', fontSize: 11 }}>
                    {Object.keys(reporte.tickets).map((e, i) => <Cell key={e} fill={COLORES[(i + 2) % COLORES.length]} />)}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>

          <div className="ri-card ri-kpis">
            <h3>Indicadores clave (KPI) y SLA</h3>
            <span className="ri-sub-gris">
              Calculados desde los registros del sistema · {periodoTexto} · tickets por estado:{' '}
              {Object.entries(reporte.tickets).map(([e, n]) => `${e} ${n}`).join(' · ')}
            </span>
            <table className="ri-kpi-table">
              <thead>
                <tr><th>Indicador</th><th>Valor</th><th>Meta</th><th>Estado</th></tr>
              </thead>
              <tbody>
                {reporte.kpis.map((k) => (
                  <tr key={k.nombre}>
                    <td>{k.nombre}<div className="ri-kpi-calculo">{k.calculo}</div></td>
                    <td className="ri-kpi-valor">{k.valor}</td>
                    <td>{k.meta}</td>
                    <td className={k.cumple ? 'ri-kpi-ok' : 'ri-kpi-no'}>{k.valor === '—' ? 'Sin datos' : k.cumple ? '✓ Cumple' : '✗ No cumple'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
    </div>
  )
}

export default ReportesInventario
