export function nextPage({ page, size, total }: { page: number; size: number; total: number }) {
  return (page + 1) * size < total ? page + 1 : undefined
}
