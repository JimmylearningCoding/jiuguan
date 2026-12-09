export const yuan = (cent: number) => (cent / 100).toFixed(2)
export const unitsToCards = (units: number) => (units / 1000).toFixed(3).replace(/0+$/, '').replace(/\.$/, '')
export const nowIso = () => new Date().toISOString()
