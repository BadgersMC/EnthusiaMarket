ALTER TABLE stalls ADD COLUMN base_rent BIGINT;

-- Use the registered stall price. A closed lot is fallback evidence when its
-- buyer and amount match the stall acquisition and the bid predates it.
UPDATE stalls
SET base_rent = COALESCE(
    (SELECT MAX(ps.price) FROM purchase_signs ps WHERE ps.stall_id = stalls.id),
    (SELECT lot.starting_bid FROM auctions lot
     WHERE lot.stall_id = stalls.id
       AND NOT EXISTS (SELECT 1 FROM auction_payments pay WHERE pay.auction_id = lot.id AND pay.purpose = 'REFUND')
       AND lot.state = 'CLOSED'
       AND lot.high_bid_amount = stalls.winning_bid
       AND lot.high_placed_at <= stalls.owner_since
       AND (
           (stalls.owner_type = 'SOLO' AND lot.high_bid_guild_id IS NULL AND lot.high_bidder = stalls.owner_id)
           OR (stalls.owner_type = 'GUILD' AND lot.high_bid_guild_id = stalls.owner_id)
       )
     ORDER BY lot.high_placed_at DESC, lot.id DESC LIMIT 1),
    CASE WHEN rent_mode = 'FLAT' AND rent_flat > 0 THEN rent_flat END
);
