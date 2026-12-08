import { cn } from '../ui/cn'

export function PiePagina({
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
      <div className="mx-auto flex flex-col sm:flex-row items-center sm:justify-center justify-between gap-2">
        <div className="flex items-center gap-6 sm:gap-8">
          <div className="h-10 sm:h-12 w-[120px] sm:w-[144px] flex items-center justify-center">
            <img src="/letras_alcaldia.png" alt="Alcaldía de Montería" className="max-h-full max-w-full object-contain" loading="lazy" />
          </div>
          <span aria-hidden className="h-12 w-px bg-white/20" />
          <div className="h-10 sm:h-17 w-[120px] sm:w-[144px] flex items-center justify-center">
            <img src="/logo_taqsas.png" alt="TAQSAS" className="max-h-full max-w-full object-contain" loading="lazy" />
          </div>
          {/* <span aria-hidden className="sm:h-12 sm:w-px sm:bg-white/20" /> */}
        </div>
          <p className="sm:ml-20 text-[15px] text-center sm:text-right">
            © {anio} <span className="text-dorado font-bold">BUSINÚ</span> - Transporte fluvial por el río Sinú
          </p>
      </div>
    </footer>
  )
}
