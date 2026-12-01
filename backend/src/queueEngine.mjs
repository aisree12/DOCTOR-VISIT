// Authoritative server-side Hybrid Appointment & Queue Engine

export const ARRIVAL_WINDOWS = {
  MORNING_EARLY: { code: 'MORNING_EARLY', label: '09:00 AM - 10:30 AM', startMinutes: 540 },
  MORNING_LATE: { code: 'MORNING_LATE', label: '10:30 AM - 12:30 PM', startMinutes: 630 },
  EVENING_EARLY: { code: 'EVENING_EARLY', label: '05:00 PM - 06:30 PM', startMinutes: 1020 },
  EVENING_LATE: { code: 'EVENING_LATE', label: '06:30 PM - 08:00 PM', startMinutes: 1110 }
};

export function checkAvailabilityForBooking(availabilityRow, hospitalSettings, isStaffOverride = false) {
  if (!availabilityRow) {
    return isStaffOverride
      ? { allowed: true, reason: null }
      : { allowed: false, reason: 'CHAMBER_NOT_CONFIRMED' };
  }
  if (Number(availabilityRow.schedule_visible) === 0 && !isStaffOverride) {
    return { allowed: false, reason: 'SCHEDULE_VISIBILITY_OFF' };
  }
  if (Number(availabilityRow.is_holiday_or_leave) === 1 && !isStaffOverride) {
    return { allowed: false, reason: 'DOCTOR_ON_LEAVE_OR_HOLIDAY' };
  }
  if (
    availabilityRow.location_status === 'OUT_OF_STATION' &&
    !isStaffOverride
  ) {
    return { allowed: false, reason: 'DOCTOR_OUT_OF_STATION' };
  }
  if (availabilityRow.chamber_status === 'NOT_CONFIRMED' && !isStaffOverride) {
    return { allowed: false, reason: 'CHAMBER_NOT_CONFIRMED' };
  }
  if (availabilityRow.chamber_status === 'PAUSED_NOT_IN_CHAMBER' && !isStaffOverride) {
    return { allowed: false, reason: 'CHAMBER_PAUSED' };
  }
  return { allowed: true, reason: null };
}

export function recalculateQueueEstimates({
  entries,
  avgConsultMinutes = 12,
  sessionStartMinutes = 540,
  delayMinutes = 0,
  breakActive = false,
  breakMinutes = 0,
  chamberStatus = 'NOT_CONFIRMED',
  currentClockMinutes = 585
}) {
  const activeEntry = entries.find((e) => e.status === 'IN_CONSULTATION');
  const waiting = entries
    .filter((e) => e.status === 'WAITING')
    .sort((a, b) => {
      if (Number(b.is_emergency_priority) !== Number(a.is_emergency_priority)) {
        return Number(b.is_emergency_priority) - Number(a.is_emergency_priority);
      }
      return Number(a.queue_number) - Number(b.queue_number);
    });

  const pauseBuffer = chamberStatus === 'PAUSED_NOT_IN_CHAMBER' ? 20 : 0;
  const breakBuffer = breakActive ? Number(breakMinutes || 0) : 0;
  const baseStart = Math.max(sessionStartMinutes + delayMinutes, currentClockMinutes) + breakBuffer + pauseBuffer;

  const updates = [];
  let cursor = baseStart;

  if (activeEntry) {
    updates.push({ id: activeEntry.id, estimated_consult_minutes: currentClockMinutes });
    cursor = currentClockMinutes + avgConsultMinutes;
  }

  for (const item of waiting) {
    const win = ARRIVAL_WINDOWS[item.arrival_window] || ARRIVAL_WINDOWS.MORNING_LATE;
    const windowFloor = Math.max(cursor, win.startMinutes + delayMinutes);
    const eta = Number(item.is_emergency_priority) === 1 ? cursor : windowFloor;
    updates.push({ id: item.id, estimated_consult_minutes: eta });
    cursor = eta + avgConsultMinutes;
  }

  return updates;
}

export function formatBookingReference(hospitalId, queueNumber, operatingDate) {
  const datePart = String(operatingDate).replace(/-/g, '').slice(-4);
  const hospPart = String(hospitalId).slice(-2).toUpperCase();
  const qPart = String(queueNumber).padStart(3, '0');
  return `DV-${hospPart}${datePart}-${qPart}`;
}
