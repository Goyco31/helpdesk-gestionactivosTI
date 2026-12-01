import { useState } from 'react'
import { Link } from 'react-router-dom'
import api, { sesion } from '../api/cliente'
import './Ayuda.css'

// Guía rápida de lo que cada rol hace con más frecuencia
const GUIAS = {
  'Usuario Final': [
    { titulo: 'Pedir ayuda a TI', texto: 'Mis solicitudes → Crear ticket. Elige la categoría, describe el problema y envía. Recibirás el número de ticket.' },
    { titulo: 'Ver el avance de tu ticket', texto: 'Mis solicitudes muestra el estado (Abierto, En proceso, Resuelto, Cerrado) y los comentarios de Soporte.' },
    { titulo: 'Consultar tus equipos', texto: 'Mis activos lista los equipos que tienes asignados o en préstamo.' },
    { titulo: 'Firmar un acta', texto: 'Firmar acta → abre el acta pendiente, revisa el PDF y confirma la firma.' },
  ],
  'Soporte TI': [
    { titulo: 'Atender un ticket', texto: 'Gestionar ticket → cambia el estado, agrega comentarios y ciérralo al resolver.' },
    { titulo: 'Asignar o prestar un equipo', texto: 'Asignar activo → elige el ticket, el colaborador y el activo disponible. El acta se genera sola.' },
    { titulo: 'Registrar una devolución', texto: 'Registrar devolución → elige el activo, su estado al devolverlo y el ticket.' },
    { titulo: 'Registrar o editar activos', texto: 'Registrar activo para altas; Editar / dar de baja para cambios. Consultar inventario para buscar.' },
  ],
}
GUIAS.Administrador = [
  { titulo: 'Crear y mantener cuentas', texto: 'Registrar usuario para crear cuentas; Usuarios, roles y permisos para editar datos, cambiar el rol o desactivar una cuenta.' },
  { titulo: 'Catálogos', texto: 'Mantenimiento de catálogos para agregar, renombrar o desactivar áreas, sedes, sociedades y categorías.' },
  { titulo: 'Reportes', texto: 'Consultar reportes muestra el inventario, los KPI y gráficos; expórtalos a Excel o PDF.' },
  { titulo: 'Auditoría', texto: 'Auditoría muestra quién creó, modificó o eliminó cada registro, con los valores anteriores y nuevos.' },
  ...GUIAS['Soporte TI'].slice(0, 2),
]

const PREGUNTAS = [
  { p: 'No me llega el código de verificación', r: 'Revisa la carpeta de spam y espera un minuto. El código vence a los 5 minutos: si venció, vuelve a iniciar sesión para recibir uno nuevo.' },
  { p: 'El sistema dice «No se pudo conectar con el servidor»', r: 'El servidor puede estar reiniciándose. Espera unos minutos e inténtalo de nuevo; si continúa, avisa a Soporte TI.' },
  { p: 'Olvidé mi contraseña', r: 'Pide a Soporte TI o al Administrador que la restablezca; por seguridad no se envía por correo.' },
  { p: '¿Por qué no puedo asignar un activo?', r: 'Cada movimiento necesita un ticket abierto y un activo disponible. El sistema muestra el motivo exacto cuando una regla no se cumple.' },
  { p: '¿Puedo modificar un acta ya firmada?', r: 'No. Las actas firmadas y el historial de movimientos no se pueden modificar; si hubo un error se registra un nuevo movimiento.' },
  { p: 'Mi sesión se cerró sola', r: 'Por seguridad la sesión vence después de unas horas. Vuelve a iniciar sesión.' },
]

const RUTA_TICKET = { 'Usuario Final': '/usuario/crear-ticket', 'Soporte TI': '/soporte/gestionar-ticket', Administrador: '/administrador/gestionar-ticket' }

function Ayuda() {
  const rol = sesion().rol || 'Usuario Final'
  const esTI = rol === 'Administrador' || rol === 'Soporte TI'
  const [abriendo, setAbriendo] = useState(null)
  const [error, setError] = useState(null)

  async function abrirManual(tipo) {
    // La pestaña se abre antes de la descarga para que el navegador no la bloquee
    const pestana = window.open('', '_blank')
    setAbriendo(tipo)
    setError(null)
    try {
      const res = await api.get(`/api/ayuda/${tipo}`, { responseType: 'blob' })
      const url = URL.createObjectURL(res.data)
      if (pestana) pestana.location.href = url
      else window.location.href = url
      setTimeout(() => URL.revokeObjectURL(url), 120_000)
    } catch {
      if (pestana) pestana.close()
      setError('No se pudo abrir el manual. Inténtalo de nuevo.')
    } finally {
      setAbriendo(null)
    }
  }

  return (
    <div className="ay-wrap">
      <h1>Ayuda</h1>
      <p className="ay-subtitle">Manuales, guía rápida y respuestas a las dudas más comunes.</p>

      {error && <p className="ay-error">{error}</p>}

      <div className="ay-manuales">
        <div className="ay-card ay-manual">
          <div className="ay-icono">📘</div>
          <div>
            <h3>Manual de usuario</h3>
            <p>Paso a paso de cada pantalla del sistema para colaboradores, Soporte TI y Administración.</p>
            <button className="ay-btn" onClick={() => abrirManual('manual-usuario')} disabled={abriendo !== null}>
              {abriendo === 'manual-usuario' ? 'Abriendo…' : 'Abrir manual (PDF)'}
            </button>
          </div>
        </div>
        {esTI && (
          <div className="ay-card ay-manual">
            <div className="ay-icono">🛠️</div>
            <div>
              <h3>Manual técnico</h3>
              <p>Arquitectura, instalación, configuración, base de datos, seguridad, API, despliegue y solución de problemas.</p>
              <button className="ay-btn ay-btn-azul" onClick={() => abrirManual('manual-tecnico')} disabled={abriendo !== null}>
                {abriendo === 'manual-tecnico' ? 'Abriendo…' : 'Abrir manual (PDF)'}
              </button>
            </div>
          </div>
        )}
      </div>

      <div className="ay-grid">
        <div className="ay-card">
          <h3>Guía rápida · {rol}</h3>
          <ol className="ay-guia">
            {(GUIAS[rol] || GUIAS['Usuario Final']).map((g) => (
              <li key={g.titulo}><strong>{g.titulo}</strong><span>{g.texto}</span></li>
            ))}
          </ol>
        </div>

        <div className="ay-card">
          <h3>Preguntas frecuentes</h3>
          <div className="ay-faq">
            {PREGUNTAS.map((q) => (
              <details key={q.p}>
                <summary>{q.p}</summary>
                <p>{q.r}</p>
              </details>
            ))}
          </div>
        </div>
      </div>

      <div className="ay-card ay-contacto">
        <div>
          <h3>¿No encontraste lo que buscabas?</h3>
          <p>Registra un ticket y el equipo de Soporte TI te responderá según la prioridad (SLA).</p>
        </div>
        <Link className="ay-btn" to={RUTA_TICKET[rol] || RUTA_TICKET['Usuario Final']}>
          {rol === 'Usuario Final' ? 'Crear ticket' : 'Ir a tickets'}
        </Link>
      </div>
    </div>
  )
}

export default Ayuda
