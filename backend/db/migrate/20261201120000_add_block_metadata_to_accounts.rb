class AddBlockMetadataToAccounts < ActiveRecord::Migration[8.1]
  def change
    add_column :accounts, :block_category, :string, limit: 30
    add_column :accounts, :block_reason, :string, limit: 255
    add_column :accounts, :blocked_at, :datetime

    add_check_constraint :accounts,
      "block_category IS NULL OR block_category::text = ANY (ARRAY['fraud'::character varying::text, 'suspicious_activity'::character varying::text, 'judicial'::character varying::text, 'administrative'::character varying::text, 'other'::character varying::text])",
      name: "accounts_block_category_valid"

    reversible do |dir|
      dir.up do
        execute <<~SQL.squish
          UPDATE accounts
          SET block_category = 'fraud',
              block_reason = fraud_block_reason,
              blocked_at = COALESCE(fraud_blocked_at, updated_at)
          WHERE fraud_blocked = TRUE
        SQL
      end
    end
  end
end
