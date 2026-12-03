export default function GroupedList({ rows, groupBy, renderRow, className, heading: Heading = 'h2' }) {
  const groups = new Map();

  for (const row of rows) {
    const label = groupBy(row);
    if (!groups.has(label)) groups.set(label, []);
    groups.get(label).push(row);
  }

  return (
    <div className={`grouped-list ${className}`}>
      {[...groups].map(([label, items]) => (
        <section key={label}>
          <div className="grouped-list-heading">
            <Heading>{label}</Heading>
            <span>{items.length} kayıt</span>
          </div>
          <ul className="grouped-list-rows">
            {items.map((item) => <li key={item.id} className="grouped-list-row">{renderRow(item)}</li>)}
          </ul>
        </section>
      ))}
    </div>
  );
}
