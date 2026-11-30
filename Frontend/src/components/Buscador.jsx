import { useEffect, useRef, useState } from 'react'
import './Buscador.css'

/**
 * Caja de búsqueda con espera de 350 ms: consulta al backend cuando el usuario deja de
 * escribir, no en cada tecla. Muestra un indicador animado mientras busca.
 */
function Buscador({ onBuscar, buscando = false, placeholder = 'Buscar…' }) {
  const [texto, setTexto] = useState('')
  const primera = useRef(true)

  useEffect(() => {
    if (primera.current) { primera.current = false; return }
    const t = setTimeout(() => onBuscar(texto.trim()), 350)
    return () => clearTimeout(t)
    // onBuscar puede cambiar en cada render del padre; solo importa el texto
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [texto])

  return (
    <div className="bs-caja">
      <span className="bs-lupa" aria-hidden="true">⌕</span>
      <input
        type="search"
        value={texto}
        placeholder={placeholder}
        onChange={(e) => setTexto(e.target.value)}
        aria-label={placeholder}
      />
      {buscando && <span className="bs-spinner" role="status" aria-label="Buscando" />}
      {!buscando && texto && (
        <button type="button" className="bs-limpiar" onClick={() => setTexto('')} aria-label="Limpiar búsqueda">×</button>
      )}
    </div>
  )
}

export default Buscador
