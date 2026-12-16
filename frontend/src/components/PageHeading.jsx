export default function PageHeading({ title, children }) {
  return <div className="page-heading">
    <h1 id="page-title" tabIndex={-1}>{title}</h1>
    {children && <div className="button-row">{children}</div>}
  </div>;
}
