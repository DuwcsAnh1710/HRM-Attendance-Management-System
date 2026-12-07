import { useCallback, useEffect, useState } from 'react';
import { attendanceApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { Badge, StatusBadge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Input } from '../components/ui/FormControls';
import { Modal } from '../components/ui/Modal';
import { Banner, EmptyState, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';
import { USE_MOCK } from '../config/env';
import {
  formatDate,
  formatDurationMinutes,
  formatLongDateTitle,
  formatTime,
  startOfMonthIso,
  toIsoDate,
} from '../utils/format';

function getBrowserPosition() {
  return new Promise((resolve, reject) => {
    if (!navigator.geolocation) {
      reject(new Error('Trình duyệt không hỗ trợ lấy tọa độ vị trí để chấm công qua API thật.'));
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (pos) =>
        resolve({
          latitude: Number(pos.coords.latitude.toFixed(6)),
          longitude: Number(pos.coords.longitude.toFixed(6)),
          gpsAccuracyMeters: Number((pos.coords.accuracy || 15).toFixed(2)),
        }),
      () =>
        reject(
          new Error(
            'Không lấy được tọa độ vị trí từ trình duyệt. Backend yêu cầu tọa độ GPS để chấm công (xem API_GAPS.md).',
          ),
        ),
      { enableHighAccuracy: true, timeout: 8000 },
    );
  });
}

function getCurrentMinutesHcm() {
  const now = new Date();
  const h = Number(
    new Intl.DateTimeFormat('en-GB', {
      timeZone: 'Asia/Ho_Chi_Minh',
      hour: '2-digit',
      hour12: false,
    }).format(now),
  );
  const m = Number(
    new Intl.DateTimeFormat('en-GB', {
      timeZone: 'Asia/Ho_Chi_Minh',
      minute: '2-digit',
    }).format(now),
  );
  return h * 60 + m;
}

export function MyAttendancePage() {
  const { hasPermission } = useAuth();
  const canCheckIn = hasPermission('ATTENDANCE_CHECKIN');
  const canRead = hasPermission('ATTENDANCE_READ');

  const [from, setFrom] = useState(() => startOfMonthIso());
  const [to, setTo] = useState(() => toIsoDate());
  const [statusData, setStatusData] = useState(null);
  const [history, setHistory] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [punching, setPunching] = useState(false);
  const [punchError, setPunchError] = useState('');
  const [punchSuccess, setPunchSuccess] = useState(null);
  const [confirmOutMode, setConfirmOutMode] = useState(null); // 'normal' | 'early' | null

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [st, hist] = await Promise.all([
        canCheckIn ? attendanceApi.status() : Promise.resolve(null),
        canRead ? attendanceApi.myHistory({ from, to }) : Promise.resolve([]),
      ]);
      setStatusData(st);
      setHistory(hist || []);
    } catch (err) {
      setError(err.message || 'Không thể tải dữ liệu chấm công.');
    } finally {
      setLoading(false);
    }
  }, [from, to, canCheckIn, canRead]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const executePunch = async (isCheckIn) => {
    setPunching(true);
    setPunchError('');
    setPunchSuccess(null);
    try {
      let payload = {
        clientRequestId: crypto.randomUUID(),
      };
      if (!USE_MOCK) {
        const coords = await getBrowserPosition();
        payload = { ...payload, ...coords };
      }
      const res = isCheckIn
        ? await attendanceApi.checkIn(payload)
        : await attendanceApi.checkOut(payload);
      setPunchSuccess({ isCheckIn, ...res });
      setConfirmOutMode(null);
      await loadData();
    } catch (err) {
      setPunchError(err.message || 'Không thể thực hiện chấm công.');
      setConfirmOutMode(null);
    } finally {
      setPunching(false);
    }
  };

  const handleClickCheckOut = () => {
    if (statusData?.shiftEnd) {
      const [eh, em] = String(statusData.shiftEnd).split(':').map(Number);
      if (getCurrentMinutesHcm() < eh * 60 + em) {
        setConfirmOutMode('early');
        return;
      }
    }
    setConfirmOutMode('normal');
  };

  const todayDone = Boolean(statusData?.firstCheckIn && statusData?.lastCheckOut);
  const checkedInOnly = Boolean(statusData?.firstCheckIn && !statusData?.lastCheckOut);

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">CÁ NHÂN / CHẤM CÔNG</p>
          <h1 className="page-title">
            {todayDone
              ? 'Đã hoàn tất chấm công'
              : checkedInOnly
                ? `Đã check-in lúc ${formatTime(statusData.firstCheckIn)}`
                : 'Chấm công hôm nay'}
          </h1>
          <p className="page-subtitle">
            {formatLongDateTitle()} ·{' '}
            {statusData?.shiftStart && statusData?.shiftEnd
              ? `Giờ làm ca ${statusData.shiftName}: ${formatTime(statusData.shiftStart)}–${formatTime(statusData.shiftEnd)}`
              : 'Giờ làm tham chiếu 08:00–17:00'}
          </p>
        </div>

        {canCheckIn && statusData?.hasAssignmentToday !== false && (
          <div className="page-actions">
            {!statusData?.firstCheckIn && (
              <Button loading={punching} onClick={() => executePunch(true)}>
                Check-in
              </Button>
            )}
            {checkedInOnly && (
              <Button loading={punching} onClick={handleClickCheckOut}>
                Check-out
              </Button>
            )}
          </div>
        )}
      </div>

      {!canCheckIn && (
        <Banner variant="info">
          Vai trò hiện tại không có quyền ATTENDANCE_CHECKIN trong backend seed; bạn vẫn xem được lịch sử chấm công cá nhân bên dưới.
        </Banner>
      )}
      {statusData?.hasAssignmentToday === false && (
        <Banner variant="warning">
          Bạn chưa được phân ca làm việc cho hôm nay nên chưa thể thực hiện check-in/check-out.
        </Banner>
      )}
      {punchError && <Banner variant="danger">{punchError}</Banner>}
      {punchSuccess && (
        <Banner variant="success">
          {punchSuccess.isCheckIn
            ? `Đã ghi nhận check-in lúc ${formatTime(punchSuccess.eventTime)}${
                punchSuccess.lateMinutes > 0
                  ? ` (đi muộn ${punchSuccess.lateMinutes} phút)`
                  : ''
              }.`
            : `Đã ghi nhận check-out lúc ${formatTime(punchSuccess.eventTime)}${
                punchSuccess.earlyLeaveMinutes > 0
                  ? ` (về sớm ${punchSuccess.earlyLeaveMinutes} phút)`
                  : ''
              }.`}
        </Banner>
      )}

      {loading && <LoadingState label="Đang tải trạng thái chấm công..." />}
      {!loading && error && <ErrorState message={error} onRetry={loadData} />}

      {!loading && !error && (
        <>
          <section className="card stack-md">
            <div className="detail-grid">
              <div className="detail-item">
                <span className="detail-label">Ngày làm việc</span>
                <span className="detail-value">{formatDate(statusData?.workDate || toIsoDate())}</span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Trạng thái hôm nay</span>
                <div style={{ marginTop: '4px' }}>
                  {statusData?.attendanceStatus ? (
                    <StatusBadge status={statusData.attendanceStatus} />
                  ) : (
                    <Badge variant="neutral">Chưa check-in</Badge>
                  )}
                </div>
              </div>
              <div className="detail-item">
                <span className="detail-label">CHECK-IN</span>
                <span className="detail-value" style={{ fontSize: '20px' }}>
                  {statusData?.firstCheckIn ? formatTime(statusData.firstCheckIn) : '— — : — —'}
                </span>
                <span className="muted-note">
                  {statusData?.firstCheckIn ? 'Đã ghi nhận' : 'Chưa bắt đầu làm việc'}
                </span>
              </div>
              <div className="detail-item">
                <span className="detail-label">CHECK-OUT</span>
                <span className="detail-value" style={{ fontSize: '20px' }}>
                  {statusData?.lastCheckOut ? formatTime(statusData.lastCheckOut) : '— — : — —'}
                </span>
                <span className="muted-note">
                  {statusData?.lastCheckOut
                    ? 'Đã hoàn tất'
                    : statusData?.firstCheckIn
                      ? 'Chờ check-out cuối ca'
                      : 'Cần check-in trước'}
                </span>
              </div>
            </div>
            <p className="muted-note">
              Thời gian được ghi nhận từ hệ thống theo múi giờ Asia/Ho_Chi_Minh. Mỗi ngày chỉ có một bản ghi cho mỗi ca.
            </p>
          </section>

          <section className="stack-md">
            <div className="section-header" style={{ marginBottom: 0 }}>
              <h2 className="section-title">Lịch sử chấm công</h2>
            </div>

            <div className="card">
              <div className="filter-bar" style={{ marginBottom: 0 }}>
                <div className="filter-field">
                  <Input
                    label="Từ ngày"
                    type="date"
                    value={from}
                    onChange={(e) => setFrom(e.target.value)}
                  />
                </div>
                <div className="filter-field">
                  <Input
                    label="Đến ngày"
                    type="date"
                    value={to}
                    onChange={(e) => setTo(e.target.value)}
                  />
                </div>
              </div>
            </div>

            {history.length === 0 ? (
              <EmptyState
                title="Chưa có lịch sử chấm công"
                description="Không có bản ghi chấm công nào trong khoảng thời gian đã chọn."
              />
            ) : (
              <Table
                rowKey={(r) => r.attendanceId}
                rows={history}
                columns={[
                  {
                    key: 'workDate',
                    label: 'Ngày',
                    render: (r) => formatDate(r.workDate),
                  },
                  {
                    key: 'firstCheckIn',
                    label: 'Check-in',
                    render: (r) => formatTime(r.firstCheckIn),
                  },
                  {
                    key: 'lastCheckOut',
                    label: 'Check-out',
                    render: (r) => formatTime(r.lastCheckOut),
                  },
                  {
                    key: 'totalWorkMinutes',
                    label: 'Tổng thời gian',
                    render: (r) => formatDurationMinutes(r.totalWorkMinutes),
                  },
                  {
                    key: 'flags',
                    label: 'Ghi chú giờ',
                    render: (r) => {
                      const tags = [];
                      if (r.lateMinutes > 0) tags.push(`Đi muộn ${r.lateMinutes} phút`);
                      if (r.earlyLeaveMinutes > 0) tags.push(`Về sớm ${r.earlyLeaveMinutes} phút`);
                      return tags.length > 0 ? tags.join(' · ') : 'Đúng giờ';
                    },
                  },
                  {
                    key: 'status',
                    label: 'Trạng thái',
                    render: (r) => <StatusBadge status={r.status} />,
                  },
                ]}
              />
            )}
          </section>
        </>
      )}

      <Modal
        open={Boolean(confirmOutMode)}
        onClose={() => setConfirmOutMode(null)}
        eyebrow={confirmOutMode === 'early' ? 'CẢNH BÁO CHECK-OUT SỚM' : 'XÁC NHẬN'}
        title={confirmOutMode === 'early' ? 'Bạn đang check-out sớm' : 'Xác nhận check-out'}
        subtitle={
          confirmOutMode === 'early'
            ? `Chưa đến giờ kết thúc ca (${formatTime(statusData?.shiftEnd)}). Bản ghi sẽ tính là về sớm.`
            : 'Sau khi xác nhận, hệ thống sẽ chốt giờ kết thúc làm việc hôm nay.'
        }
        footer={
          <>
            <Button variant="secondary" onClick={() => setConfirmOutMode(null)}>
              Quay lại
            </Button>
            <Button
              variant={confirmOutMode === 'early' ? 'danger' : 'primary'}
              loading={punching}
              onClick={() => executePunch(false)}
            >
              Xác nhận check-out
            </Button>
          </>
        }
      >
        <p className="muted-note">
          Giờ check-in đã ghi nhận: {formatTime(statusData?.firstCheckIn)}. Sau khi check-out hoàn tất, bạn không thể check-in lại cho ca này.
        </p>
      </Modal>
    </div>
  );
}
