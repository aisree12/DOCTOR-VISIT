// Authoritative server-side Hybrid Appointment & Queue Engine

export const KANNADA_QUEUE_ALERT_MESSAGE =
  'ನಿಮ್ಮ ಸರದಿ ಬರಲಿದೆ, ಸಿದ್ಧರಾಗಿ ಇರಿ. ದಯವಿಟ್ಟು ವೈದ್ಯರ ಕೊಠಡಿಯ ಹತ್ತಿರ ಕಾಯಿರಿ.';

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

export function selectNextEligiblePatients(entries, count = 3) {
  return [...entries]
    .filter((entry) => entry.status === 'WAITING')
    .sort((a, b) => {
      const returnDiff = Number(b.is_priority_return || 0) - Number(a.is_priority_return || 0);
      if (returnDiff !== 0) return returnDiff;
      const emergencyDiff = Number(b.is_emergency_priority || 0) - Number(a.is_emergency_priority || 0);
      if (emergencyDiff !== 0) return emergencyDiff;
      return Number(a.queue_number) - Number(b.queue_number);
    })
    .slice(0, Math.max(0, count));
}

export function recalculateQueueEstimates({
  entries,
  avgConsultMinutes = 12,
  delayMinutes = 0,
  breakActive = false,
  breakMinutes = 0,
  chamberStatus = 'NOT_CONFIRMED',
  currentClockMinutes = 585
}) {
  // Each configured clinic session is an independent queue for ETA calculations.
  // A consultation in the afternoon must never push the evening session's ETA.
  const groups = new Map();
  for (const entry of entries) {
    const key = entry.session_id || entry.arrival_window || 'DEFAULT_SESSION';
    if (!groups.has(key)) groups.set(key, []);
    groups.get(key).push(entry);
  }

  const updates = [];
  for (const sessionEntries of groups.values()) {
    const legacyWindow = ARRIVAL_WINDOWS[sessionEntries[0]?.arrival_window] || ARRIVAL_WINDOWS.MORNING_LATE;
    const sessionStart = Number(sessionEntries[0]?.session_start_minutes ?? legacyWindow.startMinutes);
    const activeEntry = sessionEntries.find((entry) => entry.status === 'IN_CONSULTATION');
    const waiting = selectNextEligiblePatients(sessionEntries, sessionEntries.length);

    const pauseBuffer = chamberStatus === 'PAUSED_NOT_IN_CHAMBER' ? 20 : 0;
    const breakBuffer = breakActive ? Number(breakMinutes || 0) : 0;
    const baseStart = Math.max(sessionStart + delayMinutes, currentClockMinutes) + breakBuffer + pauseBuffer;
    let cursor = baseStart;

    if (activeEntry) {
      updates.push({ id: activeEntry.id, estimated_consult_minutes: currentClockMinutes });
      cursor = currentClockMinutes + avgConsultMinutes;
    }

    for (const item of waiting) {
      const eta = Math.max(cursor, sessionStart + delayMinutes);
      updates.push({ id: item.id, estimated_consult_minutes: eta });
      cursor = eta + avgConsultMinutes;
    }
  }

  return updates;
}

export function formatBookingReference(hospitalId, queueNumber, operatingDate) {
  const datePart = String(operatingDate).replace(/-/g, '').slice(-4);
  const hospPart = String(hospitalId).slice(-2).toUpperCase();
  const qPart = String(queueNumber).padStart(3, '0');
  return `DA-${hospPart}${datePart}-${qPart}`;
}
