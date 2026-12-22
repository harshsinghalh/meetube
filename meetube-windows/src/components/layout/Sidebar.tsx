import React from 'react';
import {
  Clock,
  Compass,
  Download,
  Film,
  Home,
  Library,
  Music2,
  Settings,
  User,
  Users,
} from 'lucide-react';
import { useApp } from '../../state/appStore';
import type { RouteName } from '../../types';

interface NavEntry {
  id: RouteName;
  label: string;
  icon: React.ReactNode;
}

export const Sidebar: React.FC = () => {
  const { route, navigate, sidebarCollapsed, downloads } = useApp();
  const activeDownloads = downloads.filter((d) => d.status === 'downloading' || d.status === 'muxing' || d.status === 'queued').length;

  const mainNav: NavEntry[] = [
    { id: 'home', label: 'Home', icon: <Home size={18} /> },
    { id: 'shorts', label: 'Shorts', icon: <Film size={18} /> },
    { id: 'subscriptions', label: 'Subscriptions', icon: <Users size={18} /> },
    { id: 'meetune', label: 'MeeTune Music', icon: <Music2 size={18} /> },
  ];

  const libraryNav: NavEntry[] = [
    { id: 'you', label: 'You & Recap', icon: <User size={18} /> },
    { id: 'playlists', label: 'Playlists & History', icon: <Library size={18} /> },
    { id: 'downloads', label: activeDownloads > 0 ? `Downloads (${activeDownloads})` : 'Downloads', icon: <Download size={18} /> },
    { id: 'notifications', label: 'Inbox', icon: <Clock size={18} /> },
    { id: 'settings', label: 'Settings', icon: <Settings size={18} /> },
  ];

  const compactNav: NavEntry[] = [
    { id: 'home', label: 'Home', icon: <Home size={18} /> },
    { id: 'shorts', label: 'Shorts', icon: <Film size={18} /> },
    { id: 'meetune', label: 'Music', icon: <Compass size={18} /> },
    { id: 'downloads', label: 'Saved', icon: <Download size={18} /> },
    { id: 'settings', label: 'Settings', icon: <Settings size={18} /> },
  ];

  return (
    <>
      <aside className={`sidebar glass ${sidebarCollapsed ? 'collapsed' : ''}`} aria-label="Primary Navigation">
        {mainNav.map((item) => (
          <button
            key={item.id}
            className={`nav-item ${route === item.id ? 'active' : ''}`}
            onClick={() => navigate(item.id)}
            title={item.label}
          >
            {item.icon}
            <span className="nav-label">{item.label}</span>
          </button>
        ))}

        <div className="nav-section-label">Library</div>
        {libraryNav.map((item) => (
          <button
            key={item.id}
            className={`nav-item ${route === item.id ? 'active' : ''}`}
            onClick={() => navigate(item.id)}
            title={item.label}
          >
            {item.icon}
            <span className="nav-label">{item.label}</span>
          </button>
        ))}
      </aside>

      <nav className="compact-bottom-dock glass" aria-label="Compact Navigation">
        {compactNav.map((item) => (
          <button
            key={item.id}
            className={`compact-dock-btn ${route === item.id ? 'active' : ''}`}
            onClick={() => navigate(item.id)}
          >
            {item.icon}
            <span>{item.label}</span>
          </button>
        ))}
      </nav>
    </>
  );
};
