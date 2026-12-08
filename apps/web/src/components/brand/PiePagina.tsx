import { cn } from '../ui/cn'

/**
 * Pie de página institucional: logo de la Alcaldía de Montería y espacio para el logo de TAQSAS.
 *
 * Ambos logos se muestran a la misma altura sobre la banda azul noche (el logo de Montería es blanco
 * sobre transparente, por eso la banda debe ser oscura). Mientras no exista el archivo de TAQSAS se
 * muestra un recuadro punteado del mismo tamaño; para activarlo, deje la imagen en
 * `apps/web/public/logo_taqsas.png` (preferiblemente blanca o clara, fondo transparente) y pase
 * `logoTaqsas="/logo_taqsas.png"`.
 *
 * - `variante="login"`: pie a todo el ancho en la pantalla de acceso.
 * - `variante="app"` (por defecto): pie dentro del área de contenido de la aplicación.
 */
export function PiePagina({
  logoTaqsas,
  variante = 'app',
  className,
}: {
  logoTaqsas?: string
  variante?: 'app' | 'login'
  className?: string
}) {
  const anio = new Date().getFullYear()
  // Misma caja para los dos logos: así quedan del mismo tamaño visual.
  const caja = 'h-10 sm:h-12 w-[120px] sm:w-[144px] flex items-center justify-center'
  return (
    <footer
      className={cn(
        'no-imprimir bg-noche text-white/75',
        variante === 'login' ? 'px-6 py-5' : 'px-4 sm:px-8 py-5 mt-8',
        className,
      )}
    >
      <div className="mx-auto max-w-[1200px] flex flex-col sm:flex-row items-center justify-between gap-4">
        <div className="flex items-center gap-6 sm:gap-8">
          <div className={caja}>
            <img src="/letras_alcaldia.png" alt="Alcaldía de Montería" className="max-h-full max-w-full object-contain" loading="lazy" />
          </div>
          <span aria-hidden className="h-8 w-px bg-white/20" />
          <div className={caja}>
            {logoTaqsas ? (
              <img src={logoTaqsas} alt="TAQSAS" className="max-h-full max-w-full object-contain" loading="lazy" />
            ) : (
              <div
                className="size-full rounded-[10px] border border-dashed border-white/35 flex items-center justify-center text-[11px] font-bold tracking-[.08em] uppercase text-white/45"
                aria-label="Espacio reservado para el logo de TAQSAS"
              >
                Logo TAQSAS
              </div>
            )}
          </div>
        </div>
        <p className="m-0 text-[12px] text-center sm:text-right">
          © {anio} <span className="text-dorado font-bold">BUSINÚ</span> · Transporte fluvial por el río Sinú
        </p>
      </div>
    </footer>
  )
}
