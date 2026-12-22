import React, { useEffect, useState } from 'react';
import ReactDOM from 'react-dom/client';
import App from './App';
import { PipWindow } from './pages/PipWindow';
import { AppProvider } from './state/appStore';
import './index.css';

const Root: React.FC = () => {
  const [isPip, setIsPip] = useState(
    () => typeof window !== 'undefined' && window.location.hash.startsWith('#pip'),
  );
  useEffect(() => {
    const onHash = () => setIsPip(window.location.hash.startsWith('#pip'));
    window.addEventListener('hashchange', onHash);
    return () => window.removeEventListener('hashchange', onHash);
  }, []);
  if (isPip) return <PipWindow />;
  return (
    <AppProvider>
      <App />
    </AppProvider>
  );
};

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <Root />
  </React.StrictMode>,
);
