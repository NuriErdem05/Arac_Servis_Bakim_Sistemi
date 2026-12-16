import { useId, useLayoutEffect, useRef } from 'react';
import Icon from './Icon';

export default function ConfirmDialog({
  title, description, subject, confirmLabel, destructive = false, onConfirm, onCancel, children,
}) {
  const dialog = useRef(null);
  const cancelButton = useRef(null);
  const titleId = useId();
  const descriptionId = useId();

  useLayoutEffect(() => {
    const element = dialog.current;
    element.showModal();
    cancelButton.current.focus();
    return () => {
      if (element.open) element.close();
    };
  }, []);

  function finish(callback) {
    dialog.current.close();
    callback();
  }

  return (
    <dialog ref={dialog} className={`confirm-dialog${destructive ? ' confirm-dialog-danger' : ''}`}
      aria-labelledby={titleId} aria-describedby={descriptionId}
      onCancel={(event) => {
        event.preventDefault();
        finish(onCancel);
      }}>
      <div className="confirm-dialog-heading">
        <span className="confirm-dialog-icon"><Icon name="info" size={22} /></span>
        <h2 id={titleId}>{title}</h2>
      </div>
      <div id={descriptionId} className="confirm-dialog-copy">
        {subject && <p className="confirm-dialog-subject">{subject}</p>}
        <p>{description}</p>
        {children}
      </div>
      <div className="button-row confirm-dialog-actions">
        <button ref={cancelButton} className="button button-secondary" type="button" onClick={() => finish(onCancel)}>
          Vazgeç
        </button>
        <button className="button button-primary confirm-dialog-submit" type="button" onClick={() => finish(onConfirm)}>
          {confirmLabel}
        </button>
      </div>
    </dialog>
  );
}
