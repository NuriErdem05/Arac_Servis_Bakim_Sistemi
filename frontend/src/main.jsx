import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import './index.css';
import './appointment.css';
import './service.css';
import './login.css';
import './confirm-dialog.css';
import App from './App';

createRoot(document.getElementById('root')).render(<StrictMode><App /></StrictMode>);
