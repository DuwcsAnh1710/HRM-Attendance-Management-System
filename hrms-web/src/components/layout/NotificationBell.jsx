import { useCallback, useEffect, useId, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { notificationApi } from '../../api/services';
import { useAuth } from '../../auth/useAuth';
import { Button } from '../ui/Button';
import { Icon } from '../ui/Icon';
import { Banner } from '../ui/StateBlocks';
import './NotificationBell.css';

const relativeTime = new Intl.RelativeTimeFormat('vi', { numeric: 'auto' });

function formatRelativeTime(value) {
  const timestamp = new Date(value).getTime();
  if (!value || !Number.isFinite(timestamp)) return '';
  const seconds = Math.max(0, Math.floor((Date.now() - timestamp) / 1000));
  if (seconds < 60) return relativeTime.format(-seconds, 'second');
  if (seconds < 3600) return relativeTime.format(-Math.floor(seconds / 60), 'minute');
  if (seconds < 86400) return relativeTime.format(-Math.floor(seconds / 3600), 'hour');
  return relativeTime.format(-Math.floor(seconds / 86400), 'day');
}

function destinationFor(entry, hasPermission) {
  if (entry.referenceType === 'LEAVE_REQUEST') {
    if (entry.type === 'LEAVE_SUBMITTED') return hasPermission('LEAVE_APPROVE') ? '/approval' : null;
    return hasPermission('LEAVE_READ') ? '/myleave' : null;
  }
  if (entry.referenceType === 'ATTENDANCE_ADJUSTMENT') {
    if (entry.type === 'ATTENDANCE_ADJUSTMENT_SUBMITTED') {
      return hasPermission('ATTENDANCE_ADJUST_APPROVE') ? '/attendance' : null;
    }
    return '/clock';
  }
  return null;
}

export function NotificationBell() {
  const [open, setOpen] = useState(false);
  const [inbox, setInbox] = useState(null);
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const root = useRef(null);
  const trigger = useRef(null);
  const readRequest = useRef(null);
  const writeRequest = useRef(null);
  const panelId = useId();
  const navigate = useNavigate();
  const { hasPermission } = useAuth();
  const unread = inbox?.unreadCount ?? 0;

  const loadInbox = useCallback(async () => {
    if (readRequest.current || writeRequest.current) return;
    const request = new AbortController();
    readRequest.current = request;
    setError('');
    try {
      const result = await notificationApi.getMyNotifications({ page: 0, size: 10 }, { signal: request.signal });
      if (!request.signal.aborted) setInbox(result);
    } catch (failure) {
      if (!request.signal.aborted) setError(failure.message || 'Không thể tải thông báo.');
    } finally {
      if (readRequest.current === request) readRequest.current = null;
    }
  }, []);

  useEffect(() => {
    const loadWhenVisible = () => {
      if (document.visibilityState === 'visible') void loadInbox();
    };
    void loadInbox();
    const timer = window.setInterval(loadWhenVisible, 60_000);
    document.addEventListener('visibilitychange', loadWhenVisible);
    return () => {
      window.clearInterval(timer);
      document.removeEventListener('visibilitychange', loadWhenVisible);
      readRequest.current?.abort();
      readRequest.current = null;
      writeRequest.current?.abort();
      writeRequest.current = null;
    };
  }, [loadInbox]);

  useEffect(() => {
    if (!open) return undefined;
    function closeOutside(event) {
      if (!root.current?.contains(event.target)) setOpen(false);
    }
    function closeOnEscape(event) {
      if (event.key !== 'Escape') return;
      setOpen(false);
      trigger.current?.focus();
    }
    document.addEventListener('pointerdown', closeOutside);
    document.addEventListener('keydown', closeOnEscape);
    return () => {
      document.removeEventListener('pointerdown', closeOutside);
      document.removeEventListener('keydown', closeOnEscape);
    };
  }, [open]);

  function goTo(destination) {
    if (!destination) return;
    setOpen(false);
    navigate(destination);
  }

  async function markRead(entry, destination) {
    if (!inbox || writeRequest.current) return;
    if (entry?.isRead) {
      goTo(destination);
      return;
    }
    const request = new AbortController();
    writeRequest.current = request;
    readRequest.current?.abort();
    readRequest.current = null;
    setSaving(true);
    setError('');
    const previous = inbox;
    setInbox({
      ...previous,
      unreadCount: entry ? Math.max(0, previous.unreadCount - 1) : 0,
      content: previous.content.map((notice) =>
        !entry || notice.id === entry.id ? { ...notice, isRead: true } : notice,
      ),
    });
    try {
      if (entry) await notificationApi.markNotificationRead(entry.id, { signal: request.signal });
      else await notificationApi.markAllNotificationsRead({ signal: request.signal });
      if (!request.signal.aborted) goTo(destination);
    } catch (failure) {
      if (!request.signal.aborted) {
        setInbox(previous);
        setError(failure.message || 'Không thể cập nhật trạng thái thông báo.');
      }
    } finally {
      if (writeRequest.current === request) {
        writeRequest.current = null;
        setSaving(false);
      }
    }
  }

  return (
    <div className="notification-bell" ref={root}>
      <button type="button" className="notification-trigger" ref={trigger}
        aria-label={unread ? `Thông báo, ${unread} chưa đọc` : 'Thông báo'}
        aria-expanded={open} aria-controls={open ? panelId : undefined}
        onClick={() => setOpen((previous) => !previous)}>
        <Icon name="bell" />
        {unread > 0 && <span className="notification-badge" aria-hidden="true">{unread > 9 ? '9+' : unread}</span>}
      </button>
      {open && (
        <section className="notification-popover" id={panelId} aria-labelledby={`${panelId}-title`}>
          <div className="notification-heading">
            <h2 id={`${panelId}-title`}>Thông báo</h2>
            <Button variant="text" size="sm" disabled={!unread || saving} onClick={() => void markRead()}>
              Đánh dấu tất cả đã đọc
            </Button>
          </div>
          {error && (
            <Banner variant="danger" action={<Button variant="text" size="sm" onClick={() => void loadInbox()}>Thử lại</Button>}>
              {error}
            </Banner>
          )}
          {!inbox && !error && <p className="notification-state" role="status">Đang tải thông báo...</p>}
          {inbox?.content.length === 0 && <p className="notification-state">Chưa có thông báo nào</p>}
          {inbox?.content.length > 0 && (
            <ul className="notification-list">
              {inbox.content.map((entry) => {
                const destination = destinationFor(entry, hasPermission);
                return (
                  <li key={entry.id}>
                    <button type="button" className="notification-item" disabled={saving || (entry.isRead && !destination)}
                      onClick={() => void markRead(entry, destination)}>
                      <span className={entry.isRead ? 'notification-dot' : 'notification-dot notification-dot--unread'}
                        aria-hidden="true" />
                      <span className="notification-copy">
                        <strong>{entry.title}</strong>
                        {!entry.isRead && <span className="notification-sr-only">Chưa đọc</span>}
                        <span>{entry.message}</span>
                        <time className="notification-time" dateTime={entry.createdAt}>{formatRelativeTime(entry.createdAt)}</time>
                      </span>
                    </button>
                  </li>
                );
              })}
            </ul>
          )}
        </section>
      )}
    </div>
  );
}
