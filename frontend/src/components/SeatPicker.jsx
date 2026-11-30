// Renders a seat map. `rows` comes from GET /events/:id/seatmap (state) or the organizer venue grid (available).
// Used read/select-only here; the venue editor passes its own onPick handler.
const STATE_LABEL = { AVAILABLE: 'available', HELD: 'held for payment', BOOKED: 'booked', UNAVAILABLE: 'unavailable', SELECTED: 'selected' }

export default function SeatPicker({ rows, selected, onToggle, disabled = false, editable = false, label = 'Seats' }) {
  return (
    <div className="seatpick">
      <div className="screen" aria-hidden="true"><span>Screen</span></div>
      <div className="seatpick-scroll">
        <div className="seat-grid" role="group" aria-label={label}>
          {rows.map((row, r) => (
            <div className="seat-row" key={row.label} style={{ '--row': r }}>
              <span className="row-name" aria-hidden="true">{row.label}</span>
              {row.seats.map((seat) => {
                const isSel = selected?.has(seat.id)
                const state = isSel ? 'SELECTED' : seat.state
                const cls = { AVAILABLE: 'seat-open', HELD: 'seat-held', BOOKED: 'seat-booked', UNAVAILABLE: 'seat-unavail', SELECTED: 'seat-yours' }[state]
                const clickable = !disabled && (editable || state === 'AVAILABLE' || state === 'SELECTED')
                const type = seat.type && seat.type !== 'REGULAR' ? `, ${seat.type.toLowerCase()}` : ''
                return (
                  <button
                    key={seat.id}
                    type="button"
                    className={`seat ${cls} seat-type-${seat.type || 'REGULAR'}`}
                    disabled={!clickable}
                    aria-pressed={isSel}
                    aria-label={`Seat ${seat.label}${type}, ${STATE_LABEL[state]}`}
                    title={`${seat.label}${type}`}
                    onClick={() => onToggle?.(seat)}
                  />
                )
              })}
            </div>
          ))}
        </div>
      </div>
      <ul className="seat-legend" aria-label="Legend">
        <li><i className="seat-key seat-open" />Available</li>
        <li><i className="seat-key seat-yours" />Selected</li>
        <li><i className="seat-key seat-held" />Held (unpaid)</li>
        <li><i className="seat-key seat-booked" />Booked</li>
        <li><i className="seat-key seat-unavail" />Unavailable</li>
        <li><i className="seat-key seat-open seat-type-PREMIUM" />Premium</li>
        <li><i className="seat-key seat-open seat-type-ACCESSIBLE" />Accessible</li>
      </ul>
    </div>
  )
}
