# Reinvestments

`reinvestments` exits part or all of one holding and lands the net proceeds in another, atomically (issue #205, called "Reinvestir" in the UI). `POST /private/v1/reinvestments` writes a `REINVESTMENT` result for the source through `PositionExitService`, then an ordinary lot or contribution on the destination, then a `finances.reinvestments` row linking the result to the destination holding. `GET /private/v1/reinvestments` pages the history newest first with both sides labelled. Because the money arrives as a normal lot or contribution, the views, the Overview and the monthly series need nothing special.

A stock or crypto destination buys at its own `current_price`, so one without a price is rejected; a fund destination gets a contribution and its `current_value` rises by the same amount. Both wallets must share a currency.

**A reinvestment cannot be undone.** `WithdrawalService.deleteWithdrawal` rejects `REINVESTMENT` results with 409, since deleting the result would leave the destination's lot or contribution behind.

**A wallet move that merges and deletes a holding repoints its reinvestments first.** `MovableHoldingRepository.reattachChildren` moves `reinvestments.destination_*_holding_id` to the matched holding along with the lots, because the destination FKs cascade and a holding that only received a reinvestment has no results to stop the delete.
