ALTER TABLE promotions
 ADD CONSTRAINT promotions_selected_amount_required CHECK (
   (discount_type='PERCENTAGE' AND percentage_value IS NOT NULL)
   OR (discount_type='FIXED_AMOUNT' AND fixed_amount IS NOT NULL)
 ) NOT VALID;
