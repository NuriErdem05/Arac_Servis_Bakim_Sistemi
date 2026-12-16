import Icon from './Icon';

export default function ActionButton({ children, href, icon, tone = 'secondary', type = 'button', ...props }) {
  const className = `button button-${tone} action-button`;
  const content = <>{icon && <Icon name={icon} size={16} />}<span>{children}</span></>;

  return href
    ? <a {...props} href={href} className={className}>{content}</a>
    : <button {...props} type={type} className={className}>{content}</button>;
}
