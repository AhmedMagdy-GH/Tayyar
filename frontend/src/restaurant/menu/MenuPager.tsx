type PageInfo = { page: number; size: number; total: number }

export function MenuPager({ data, onPage }: { data: PageInfo; onPage: (page: number) => void }) {
  if (data.total <= data.size) return null
  const lastPage = Math.ceil(data.total / data.size)
  return (
    <nav className="ops-row-actions" aria-label="Menu pagination">
      <button disabled={data.page === 0} onClick={() => onPage(data.page - 1)}>Previous</button>
      <span>Page {data.page + 1} of {lastPage}</span>
      <button disabled={data.page + 1 >= lastPage} onClick={() => onPage(data.page + 1)}>Next</button>
    </nav>
  )
}
