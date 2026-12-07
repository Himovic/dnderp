---
title: Annexe A8 — Dictionnaire de données
version: 1.0
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# Annexe A8 — Dictionnaire de données

> Annexe générée par `scripts/generate_manual_annexes.py` à partir du catalogue PostgreSQL DEV. Ne pas modifier à la main :
> relancer le script après une évolution du paramétrage par défaut.

Une base PostgreSQL, **un schéma par module** (ADR 0002). Chaque schéma a sa propre table d'historique Flyway (`flyway_schema_history`, omise ici). Les colonnes techniques `created_at`, `created_by`, `updated_at`, `updated_by`, `version` (verrouillage optimiste) sont présentes sur les entités auditées. 280 tables au total.

| Schéma | Tables |
|---|---|
| `ai` | 1 |
| `assets` | 6 |
| `bi` | 7 |
| `budget` | 4 |
| `coldchain` | 5 |
| `consolidation` | 6 |
| `crm` | 3 |
| `customerportal` | 1 |
| `expenses` | 2 |
| `finance` | 17 |
| `hr` | 19 |
| `importtransit` | 7 |
| `integration` | 8 |
| `inventory` | 15 |
| `livestock` | 7 |
| `logistics` | 5 |
| `maintenance` | 17 |
| `masterdata` | 14 |
| `payroll` | 6 |
| `planning` | 3 |
| `platform` | 46 |
| `pos` | 4 |
| `production` | 10 |
| `purchasing` | 16 |
| `quality` | 13 |
| `sales` | 17 |
| `supplierportal` | 2 |
| `tax` | 3 |
| `treasury` | 11 |
| `warehouse` | 5 |

## Schéma `ai`

| Table | Colonnes |
|---|---|
| `suggestion` | id uuid, company_id uuid, kind varchar, subject varchar, input_summary text, result text, status varchar, created_by varchar, created_at timestamptz, decided_by varchar, decided_at timestamptz, decision_comment varchar, applied_reference varchar |

## Schéma `assets`

| Table | Colonnes |
|---|---|
| `asset` | id uuid, company_id uuid, code varchar, label varchar, category_code varchar, site_id uuid, location_label varchar, cost_center varchar, barcode varchar, acquisition_date date, in_service_date date, acquisition_cost numeric, residual_value numeric, method varchar, useful_life_months integer, declining_coefficient numeric, supplier_id uuid, invoice_reference varchar, status varchar, disposal_date date, disposal_proceeds numeric, disposal_reason varchar, disposal_buyer_id uuid, disposal_requested_by varchar, created_by varchar, created_at timestamptz, validated_by varchar, validated_at timestamptz, version bigint |
| `asset_category` | code varchar, label_fr varchar, label_ar varchar, asset_account varchar, depreciation_account varchar, method varchar, useful_life_months integer, declining_coefficient numeric, active boolean |
| `asset_movement` | id uuid, asset_id uuid, moved_at date, from_site uuid, to_site uuid, from_location varchar, to_location varchar, cost_center varchar, moved_by varchar |
| `depreciation_line` | asset_id uuid, period_end date, amount numeric, accumulated numeric, net_book_value numeric, entry_number varchar |
| `inventory_campaign` | id uuid, company_id uuid, label varchar, site_id uuid, status varchar, opened_by varchar, opened_at timestamptz, closed_by varchar, closed_at timestamptz |
| `inventory_count` | campaign_id uuid, asset_id uuid, location_label varchar, scanned_by varchar, scanned_at timestamptz |

## Schéma `bi`

| Table | Colonnes |
|---|---|
| `alert` | id uuid, company_id uuid, kpi_code varchar, period date, level varchar, value numeric, threshold numeric, status varchar, raised_at timestamptz, acknowledged_by varchar, acknowledged_at timestamptz, comment varchar, closed_at timestamptz |
| `dashboard` | id uuid, code varchar, label_fr varchar, label_en varchar, label_ar varchar, icon varchar, permission varchar, position integer, created_by varchar, created_at timestamptz |
| `dashboard_kpi` | dashboard_id uuid, kpi_code varchar, seq integer, default_dimension varchar |
| `export_log` | id uuid, company_id uuid, kpi_code varchar, content varchar, filters text, purpose varchar, confidential boolean, row_count integer, sha256 varchar, exported_by varchar, exported_at timestamptz |
| `kpi` | company_id uuid, code varchar, domain varchar, unit varchar, higher_is_better boolean, warn_threshold numeric, alert_threshold numeric, target numeric, confidential boolean, active boolean, owner_role varchar, label_fr varchar, label_en varchar, label_ar varchar, dimensions varchar, updated_by varchar, updated_at timestamptz, version bigint |
| `kpi_change` | id uuid, company_id uuid, kpi_code varchar, before_value text, after_value text, reason varchar, status varchar, requested_by varchar, requested_at timestamptz, decided_by varchar, decided_at timestamptz, decision_comment varchar |
| `snapshot` | id uuid, company_id uuid, kpi_code varchar, period date, period_end date, value numeric, level varchar, warn_threshold numeric, alert_threshold numeric, duration_ms integer, computed_by varchar, computed_at timestamptz, frozen boolean, frozen_by varchar, frozen_at timestamptz, hash varchar |

## Schéma `budget`

| Table | Colonnes |
|---|---|
| `budget_line` | version_id uuid, account_prefix varchar, cost_center varchar, month integer, amount numeric |
| `budget_override` | id uuid, company_id uuid, fiscal_year integer, account varchar, cost_center varchar, amount numeric, reason varchar, status varchar, requested_by varchar, requested_at timestamptz, decided_by varchar, decided_at timestamptz |
| `budget_version` | id uuid, company_id uuid, fiscal_year integer, code varchar, label varchar, status varchar, reference boolean, based_on uuid, prepared_by varchar, prepared_at timestamptz, validated_by varchar, validated_at timestamptz, version bigint |
| `commitment` | id uuid, company_id uuid, source_module varchar, source_type varchar, source_id varchar, account varchar, cost_center varchar, commitment_date date, amount numeric, consumed numeric, status varchar, override_id uuid, created_by varchar, created_at timestamptz |

## Schéma `coldchain`

| Table | Colonnes |
|---|---|
| `excursion` | id uuid, company_id uuid, number varchar, sensor_id uuid, started_at timestamptz, ended_at timestamptz, peak_value numeric, status varchar, confirmed_at timestamptz, nonconformity_id uuid, lots_blocked integer, decision varchar, comment varchar, acknowledged_by varchar, acknowledged_at timestamptz |
| `excursion_lot` | excursion_id uuid, lot_id uuid, lot_number varchar, location_id uuid |
| `reading` | id uuid, sensor_id uuid, value numeric, read_at timestamptz, in_range boolean, recorded_by varchar |
| `sensor` | id uuid, company_id uuid, code varchar, name varchar, kind varchar, min_temp numeric, max_temp numeric, interval_minutes integer, active boolean, last_value numeric, last_read_at timestamptz, offline_alert_at timestamptz, created_by varchar, created_at timestamptz |
| `sensor_location` | sensor_id uuid, location_id uuid |

## Schéma `consolidation`

| Table | Colonnes |
|---|---|
| `consolidation_line` | run_id uuid, group_account varchar, company_id uuid, kind varchar, amount_local numeric, rate numeric, amount_group numeric |
| `consolidation_run` | id uuid, perimeter_id uuid, period_from date, period_to date, currency varchar, ic_mismatch numeric, balanced boolean, run_by varchar, run_at timestamptz |
| `elimination_rule` | perimeter_id uuid, account_prefix varchar, label varchar |
| `ic_partner` | perimeter_id uuid, company_id uuid, partner_id uuid, counterpart_company_id uuid |
| `perimeter` | id uuid, code varchar, label varchar, presentation_currency varchar, created_by varchar, created_at timestamptz |
| `perimeter_member` | perimeter_id uuid, company_id uuid, method varchar, ownership_pct numeric, functional_currency varchar |

## Schéma `crm`

| Table | Colonnes |
|---|---|
| `activity` | id uuid, opportunity_id uuid, kind varchar, subject varchar, due_at timestamptz, owner varchar, done_at timestamptz, outcome varchar, created_at timestamptz |
| `opportunity` | id uuid, company_id uuid, number varchar, title varchar, prospect_name varchar, contact_name varchar, email varchar, phone varchar, source varchar, stage varchar, amount numeric, probability integer, expected_close date, owner varchar, partner_id uuid, qualification varchar, lost_reason varchar, created_at timestamptz, closed_at timestamptz, version bigint |
| `stage_history` | id uuid, opportunity_id uuid, from_stage varchar, to_stage varchar, changed_by varchar, changed_at timestamptz, comment varchar |

## Schéma `customerportal`

| Table | Colonnes |
|---|---|
| `portal_account` | username varchar, company_id uuid, partner_id uuid, active boolean, granted_by varchar, granted_at timestamptz, revoked_by varchar, revoked_at timestamptz |

## Schéma `expenses`

| Table | Colonnes |
|---|---|
| `expense_line` | id uuid, report_id uuid, expense_date date, category varchar, description varchar, quantity numeric, amount numeric, vat numeric, over_policy boolean, justification varchar |
| `expense_report` | id uuid, company_id uuid, number varchar, employee_id uuid, title varchar, status varchar, total numeric, created_by varchar, created_at timestamptz, submitted_at timestamptz, approved_by varchar, approved_at timestamptz, checked_by varchar, checked_at timestamptz, paid_by varchar, paid_at timestamptz, decision_comment varchar, version bigint |

## Schéma `finance`

| Table | Colonnes |
|---|---|
| `account` | id uuid, company_id uuid, chart_id uuid, number varchar, label_fr varchar, label_ar varchar, account_class integer, auxiliary varchar, lettering boolean, analytic_required boolean, postable boolean, group_account varchar, active boolean, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `allocation_key` | id uuid, company_id uuid, code varchar, axis_code varchar, distribution jsonb |
| `analytic_axis` | id uuid, company_id uuid, code varchar, label varchar, required_for_classes varchar, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `analytic_value` | id uuid, axis_id uuid, code varchar, label varchar, parent_code varchar, active boolean |
| `chart` | id uuid, company_id uuid, code varchar, label varchar, is_default boolean, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `chart_template_account` | template varchar, number varchar, label_fr varchar, label_ar varchar |
| `closing_run` | id uuid, company_id uuid, period_id uuid, closing_type varchar, status varchar, started_at timestamptz, finished_at timestamptz, duration_days numeric, started_by varchar, checks jsonb |
| `entry` | id uuid, company_id uuid, journal_id uuid, period_id uuid, number varchar, entry_date date, reference varchar, description varchar, status varchar, source_module varchar, source_type varchar, source_id varchar, reversal_of uuid, reversed_by uuid, total_debit numeric, total_credit numeric, validated_by varchar, validated_at timestamptz, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `entry_line` | id uuid, entry_id uuid, line_no integer, account_id uuid, partner_id uuid, description varchar, debit numeric, credit numeric, currency varchar, currency_amount numeric, exchange_rate numeric, due_date date, lettering_code varchar, lettered_at timestamptz |
| `entry_line_analytic` | id uuid, line_id uuid, axis_code varchar, value_code varchar, amount numeric |
| `exchange_rate` | id uuid, currency varchar, rate_date date, rate_type varchar, rate_to_dzd numeric |
| `fiscal_year` | id uuid, company_id uuid, code varchar, start_date date, end_date date, status varchar, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `journal` | id uuid, company_id uuid, code varchar, label varchar, journal_type varchar, attachment_required boolean, attachment_threshold numeric, validation_required boolean, active boolean, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `period` | id uuid, company_id uuid, fiscal_year_id uuid, number integer, start_date date, end_date date, status varchar, closed_modules varchar, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `posting_scheme` | id uuid, company_id uuid, event_type varchar, journal_code varchar, description varchar, rules jsonb, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `recurring_entry` | id uuid, company_id uuid, journal_id uuid, label varchar, frequency varchar, next_date date, end_date date, lines jsonb, active boolean, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `report_line` | id uuid, report varchar, line_order integer, code varchar, label varchar, account_prefixes varchar, sign integer, is_total boolean |

## Schéma `hr`

| Table | Colonnes |
|---|---|
| `absence` | id uuid, employee_id uuid, kind varchar, start_date date, end_date date, days numeric, paid boolean, comment varchar, recorded_by varchar, recorded_at timestamptz |
| `employee` | id uuid, company_id uuid, matricule varchar, first_name varchar, last_name varchar, birth_date date, nin varchar, cnas_number varchar, org_unit_id uuid, position_id uuid, grade_id uuid, base_salary numeric, contract_type varchar, hire_date date, contract_end date, username varchar, bank_rib varchar, status varchar, created_by varchar, created_at timestamptz, validated_by varchar, validated_at timestamptz, exit_date date, version bigint |
| `employee_event` | id uuid, employee_id uuid, kind varchar, effective_date date, before_value varchar, after_value varchar, comment varchar, recorded_by varchar, recorded_at timestamptz |
| `employee_exit` | id uuid, employee_id uuid, exit_date date, reason varchar, leave_days numeric, leave_indemnity numeric, severance numeric, total numeric, it_returned boolean, badge_returned boolean, vehicle_returned boolean, discharge_signed boolean, computed_by varchar, computed_at timestamptz, access_revoked_by varchar, access_revoked_at timestamptz, status varchar, closed_by varchar, closed_at timestamptz |
| `employee_skill` | employee_id uuid, skill_id uuid, level integer, obtained_on date, expires_on date |
| `evaluation` | id uuid, campaign_id uuid, employee_id uuid, evaluator varchar, score integer, comment varchar, calibrated_score integer, proposed_raise numeric, evaluated_at timestamptz |
| `evaluation_campaign` | id uuid, company_id uuid, year integer, status varchar, raise_envelope numeric, calibrated_by varchar, envelope_validated_by varchar, created_by varchar, created_at timestamptz |
| `grade` | id uuid, company_id uuid, code varchar, name varchar, min_salary numeric, max_salary numeric |
| `hiring_request` | id uuid, company_id uuid, number varchar, position_id uuid, candidate_name varchar, proposed_salary numeric, contract_type varchar, start_date date, justification varchar, out_of_grid boolean, status varchar, requested_by varchar, requested_at timestamptz, decided_by varchar, decision_comment varchar, employee_id uuid |
| `leave_carry` | employee_id uuid, year integer, carried_days numeric, closed_by varchar, closed_at timestamptz |
| `leave_request` | id uuid, employee_id uuid, leave_type varchar, start_date date, end_date date, days numeric, reason varchar, status varchar, requested_by varchar, requested_at timestamptz, decided_by varchar, decided_at timestamptz, decision_comment varchar |
| `leave_type` | company_id uuid, code varchar, name varchar, paid boolean, uses_balance boolean |
| `org_unit` | id uuid, company_id uuid, code varchar, name varchar, parent_id uuid, manager_username varchar, cost_center varchar, created_at timestamptz |
| `position` | id uuid, company_id uuid, code varchar, title varchar, org_unit_id uuid, grade_id uuid, headcount_budget integer |
| `position_skill` | position_id uuid, skill_id uuid, required_level integer |
| `skill` | id uuid, company_id uuid, code varchar, name varchar, kind varchar, validity_months integer |
| `training_enrolment` | session_id uuid, employee_id uuid, need_id uuid, attended boolean, hot_score integer, cold_score integer |
| `training_need` | id uuid, company_id uuid, employee_id uuid, skill_id uuid, reason varchar, status varchar, created_by varchar, created_at timestamptz |
| `training_session` | id uuid, company_id uuid, number varchar, title varchar, skill_id uuid, provider_id uuid, start_date date, end_date date, hours numeric, cost numeric, status varchar, created_by varchar, created_at timestamptz, completed_by varchar, payment_validated_by varchar, payment_validated_at timestamptz |

## Schéma `importtransit`

| Table | Colonnes |
|---|---|
| `customs_declaration` | id uuid, file_id uuid, number varchar, declaration_date date, customs_office varchar, customs_value numeric, duties numeric, import_vat numeric, other_taxes numeric, broker_id uuid, recorded_by varchar, recorded_at timestamptz |
| `import_document` | id uuid, file_id uuid, doc_type varchar, reference varchar, document_id uuid, received_at date, recorded_by varchar |
| `import_file` | id uuid, company_id uuid, number varchar, po_id uuid, supplier_id uuid, incoterm varchar, currency varchar, invoice_amount_fx numeric, payment_mode varchar, domiciliation_bank varchar, domiciliation_number varchar, domiciliation_date date, status varchar, rate_used numeric, created_by varchar, created_at timestamptz, closed_by varchar, closed_at timestamptz, version bigint |
| `incoterm` | code varchar, label varchar, freight_by_buyer boolean |
| `landed_cost` | id uuid, file_id uuid, kind varchar, label varchar, amount numeric, allocation_key varchar, partner_id uuid, counter_account varchar, reference varchar, created_by varchar, created_at timestamptz |
| `landed_cost_allocation` | file_id uuid, landed_cost_id uuid, po_line_id uuid, item_id uuid, base numeric, allocated numeric |
| `shipment` | id uuid, file_id uuid, transport_mode varchar, bill_of_lading varchar, vessel varchar, port_loading varchar, port_discharge varchar, containers varchar, etd date, eta date, arrived_at date, created_at timestamptz |

## Schéma `integration`

| Table | Colonnes |
|---|---|
| `api_call` | id uuid, client_id varchar, at timestamptz, method varchar, path varchar, status integer, duration_ms bigint |
| `api_client` | id uuid, client_id varchar, name varchar, company_id uuid, role_code varchar, key_prefix varchar, key_hash varchar, status varchar, expires_at timestamptz, rate_limit_per_minute integer, created_by varchar, created_at timestamptz, approved_by varchar, approved_at timestamptz, rotated_at timestamptz, revoked_by varchar, revoked_at timestamptz, revoke_reason varchar, last_used_at timestamptz |
| `health_snapshot` | interface_code varchar, hour timestamptz, messages bigint, errors bigint, backlog bigint, open_incidents bigint, health varchar, updated_at timestamptz |
| `incident` | id uuid, interface_code varchar, message_id uuid, kind varchar, status varchar, detail varchar, raised_at timestamptz, resolved_at timestamptz, resolved_by varchar |
| `interface_def` | id uuid, code varchar, name varchar, source_system varchar, target_system varchar, data_description varchar, mode varchar, direction varchar, handler_key varchar, event_types varchar, endpoint_url varchar, secret_env varchar, company_id uuid, expected_every_minutes integer, volume_per_day integer, security_notes varchar, error_handling varchar, max_attempts integer, retry_delay_seconds integer, owner_role varchar, status varchar, updated_by varchar, updated_at timestamptz, validated_by varchar, validated_at timestamptz, created_at timestamptz, version bigint |
| `message` | id uuid, interface_id uuid, interface_code varchar, direction varchar, company_id uuid, idempotency_key varchar, event_type varchar, payload text, payload_sha256 varchar, status varchar, attempts integer, next_attempt_at timestamptz, last_error varchar, reference varchar, created_by varchar, created_at timestamptz, updated_at timestamptz, processed_at timestamptz, fixed_by varchar, fixed_at timestamptz |
| `message_event` | id uuid, message_id uuid, at timestamptz, actor varchar, action varchar, status_after varchar, detail text |
| `monitor_run` | id uuid, started_at timestamptz, duration_ms bigint, raised integer, resolved integer, open_incidents bigint, backlog bigint, triggered_by varchar |

## Schéma `inventory`

| Table | Colonnes |
|---|---|
| `cost_history` | id uuid, company_id uuid, item_id uuid, cause varchar, basis varchar, quantity numeric, value numeric, unit_cost numeric, delta_value numeric, created_by varchar, created_at timestamptz |
| `count_line` | id uuid, session_id uuid, item_id uuid, lot_id uuid, location_id uuid, expected_primary numeric, expected_secondary numeric, counted_primary numeric, counted_secondary numeric, counted_by varchar, counted_at timestamptz, client_ref varchar |
| `count_session` | id uuid, company_id uuid, number varchar, kind varchar, warehouse_id uuid, zone_code varchar, blind boolean, status varchar, created_by varchar, created_at timestamptz, validated_by varchar, validated_at timestamptz, adjustment_value numeric |
| `expiry_change` | id uuid, company_id uuid, lot_id uuid, old_expiry date, new_expiry date, reason varchar, status varchar, requested_by varchar, requested_at timestamptz, decided_by varchar, decided_at timestamptz, decision_comment varchar, version bigint |
| `expiry_event` | id uuid, company_id uuid, lot_id uuid, event_type varchar, expiry_date date, qty_primary numeric, qty_secondary numeric, detail varchar, occurred_at timestamptz |
| `item_cost` | company_id uuid, item_id uuid, basis varchar, quantity numeric, value numeric, stock_account varchar |
| `lot` | id uuid, company_id uuid, item_id uuid, lot_number varchar, expiry_date date, production_date date, status varchar, status_reason varchar, status_by varchar, release_first_by varchar, origin_type varchar, origin_ref varchar, supplier_id uuid, created_at timestamptz, version bigint |
| `movement` | id uuid, company_id uuid, number varchar, movement_type varchar, item_id uuid, lot_id uuid, from_location uuid, to_location uuid, qty_primary numeric, qty_secondary numeric, value numeric, source_type varchar, source_id varchar, reason varchar, created_by varchar, created_at timestamptz, reversal_of uuid |
| `reservation` | id uuid, company_id uuid, item_id uuid, lot_id uuid, location_id uuid, qty_primary numeric, consumed_primary numeric, source_type varchar, source_id varchar, status varchar, created_by varchar, created_at timestamptz |
| `revaluation` | id uuid, company_id uuid, number varchar, item_id uuid, basis varchar, quantity numeric, old_unit_cost numeric, new_unit_cost numeric, delta_value numeric, variance_pct numeric, reason varchar, cost_center varchar, status varchar, requested_by varchar, requested_at timestamptz, decided_by varchar, decided_at timestamptz, decision_comment varchar, entry_number varchar, version bigint |
| `stock_balance` | company_id uuid, item_id uuid, lot_id uuid, location_id uuid, qty_primary numeric, qty_secondary numeric, reserved_primary numeric |
| `transfer` | id uuid, company_id uuid, number varchar, from_warehouse uuid, to_location uuid, status varchar, vehicle varchar, created_by varchar, created_at timestamptz, shipped_by varchar, shipped_at timestamptz, received_by varchar, received_at timestamptz |
| `transfer_line` | id uuid, transfer_id uuid, item_id uuid, qty_primary numeric, lot_id uuid, from_location uuid, shipped_primary numeric, shipped_secondary numeric, received_primary numeric, received_secondary numeric, value numeric |
| `valuation_line` | run_id uuid, item_id uuid, basis varchar, stock_account varchar, quantity numeric, qty_primary numeric, qty_secondary numeric, value numeric, unit_cost numeric |
| `valuation_run` | id uuid, company_id uuid, number varchar, as_of date, stock_value numeric, ledger_value numeric, difference numeric, reconciled boolean, accounts varchar, lines_count integer, sha256 varchar, status varchar, run_by varchar, run_at timestamptz, validated_by varchar, validated_at timestamptz, version bigint |

## Schéma `livestock`

| Table | Colonnes |
|---|---|
| `animal` | id uuid, company_id uuid, tag varchar, species varchar, sex varchar, breed varchar, origin varchar, purchase_id uuid, pen_id uuid, entry_date date, entry_weight numeric, last_weight numeric, cost numeric, status varchar, exit_date date, exit_ref varchar, version bigint |
| `animal_event` | id uuid, animal_id uuid, kind varchar, at timestamptz, weight numeric, result varchar, notes varchar, withdrawal_until date, recorded_by varchar |
| `pen` | id uuid, company_id uuid, code varchar, name varchar, capacity integer |
| `purchase` | id uuid, company_id uuid, number varchar, supplier_id uuid, purchase_date date, price_per_kg numeric, head_count integer, live_weight numeric, value numeric, health_certificate varchar, entry_number varchar, created_by varchar, created_at timestamptz |
| `sale` | id uuid, company_id uuid, number varchar, customer_id uuid, sale_date date, head_count integer, live_weight numeric, price_per_kg numeric, net numeric, vat numeric, cost numeric, entry_number varchar, created_by varchar, created_at timestamptz |
| `slaughter` | id uuid, company_id uuid, number varchar, slaughter_date date, carcass_item_id uuid, head_count integer, live_weight numeric, carcass_weight numeric, yield_pct numeric, value numeric, lot_id uuid, lot_number varchar, created_by varchar, created_at timestamptz |
| `slaughter_line` | slaughter_id uuid, animal_id uuid, carcass_weight numeric |

## Schéma `logistics`

| Table | Colonnes |
|---|---|
| `driver` | id uuid, company_id uuid, code varchar, name varchar, license varchar, phone varchar, username varchar, active boolean |
| `temperature_reading` | id uuid, trip_id uuid, read_at timestamptz, temperature numeric, out_of_range boolean, recorded_by varchar |
| `trip` | id uuid, company_id uuid, number varchar, trip_date date, vehicle_id uuid, driver_id uuid, status varchar, departed_at timestamptz, returned_at timestamptz, km numeric, cost numeric, excursion_ack_by varchar, excursion_ack_reason varchar, created_by varchar, created_at timestamptz, version bigint |
| `trip_stop` | id uuid, trip_id uuid, seq integer, delivery_id uuid, delivery_number varchar, customer_name varchar, address varchar, status varchar, done_at timestamptz, remarks varchar |
| `vehicle` | id uuid, company_id uuid, code varchar, plate varchar, capacity_kg numeric, refrigerated boolean, temp_min numeric, temp_max numeric, cost_per_km numeric, active boolean |

## Schéma `maintenance`

| Table | Colonnes |
|---|---|
| `contract` | id uuid, company_id uuid, code varchar, supplier_id uuid, kind varchar, subject varchar, start_date date, end_date date, ceiling_amount numeric, response_hours integer, notice_days integer, status varchar, created_by varchar, created_at timestamptz, validated_by varchar, validated_at timestamptz, terminated_by varchar, terminated_at timestamptz, terminated_reason varchar, expiry_notified_at timestamptz, version bigint |
| `contract_equipment` | contract_id uuid, equipment_id uuid |
| `counter` | id uuid, equipment_id uuid, code varchar, unit varchar, last_value numeric, last_read_at timestamptz |
| `counter_reading` | id uuid, counter_id uuid, value numeric, read_at timestamptz, recorded_by varchar |
| `equipment` | id uuid, company_id uuid, code varchar, name varchar, parent_id uuid, kind varchar, criticality varchar, cost_center varchar, workcenter_id uuid, location_id uuid, supplier_id uuid, serial_number varchar, commissioned_on date, warranty_until date, permit_required boolean, status varchar, down_since timestamptz, created_by varchar, created_at timestamptz, version bigint |
| `plan_part` | plan_id uuid, item_id uuid, qty numeric |
| `preventive_plan` | id uuid, company_id uuid, code varchar, name varchar, equipment_id uuid, trigger_kind varchar, interval_days integer, counter_id uuid, interval_value numeric, next_due_date date, next_due_value numeric, estimated_hours numeric, operations varchar, active boolean, created_by varchar, created_at timestamptz |
| `request` | id uuid, company_id uuid, number varchar, equipment_id uuid, description varchar, criticality varchar, equipment_down boolean, status varchar, requested_by varchar, requested_at timestamptz, decided_by varchar, decision_comment varchar, workorder_id uuid |
| `spare_part` | company_id uuid, item_id uuid, reorder_point numeric, reorder_qty numeric, cost_center varchar, open_requisition_id uuid |
| `stop` | id uuid, company_id uuid, number varchar, equipment_id uuid, workorder_id uuid, cause varchar, description varchar, planned_start timestamptz, planned_end timestamptz, actual_start timestamptz, actual_end timestamptz, status varchar, requested_by varchar, requested_at timestamptz, approved_by varchar, approved_at timestamptz, started_by varchar, ended_by varchar, end_comment varchar, cancelled_by varchar, cancel_reason varchar, version bigint |
| `wo_assignment` | workorder_id uuid, technician varchar, work_date date, planned_hours numeric |
| `wo_external` | id uuid, workorder_id uuid, supplier_id uuid, description varchar, amount numeric, requisition_id uuid, report varchar, reported_by varchar, reported_at timestamptz, validated_by varchar, validated_at timestamptz, created_by varchar, created_at timestamptz, contract_id uuid |
| `wo_labour` | id uuid, workorder_id uuid, technician varchar, work_date date, hours numeric, recorded_by varchar, recorded_at timestamptz |
| `wo_part` | id uuid, workorder_id uuid, item_id uuid, qty_planned numeric, qty_issued numeric, qty_returned_plan boolean, value numeric |
| `wo_part_allocation` | id uuid, wo_part_id uuid, lot_id uuid, location_id uuid, qty_remaining numeric |
| `wo_part_issue` | id uuid, wo_part_id uuid, lot_id uuid, location_id uuid, qty numeric, value numeric, issued_by varchar, issued_at timestamptz |
| `workorder` | id uuid, company_id uuid, number varchar, kind varchar, equipment_id uuid, request_id uuid, plan_id uuid, due_key varchar, priority integer, title varchar, planned_date date, due_date date, status varchar, diagnosis varchar, diagnosed_by varchar, permit_number varchar, permit_validated_by varchar, permit_validated_at timestamptz, lockout boolean, lockout_lifted_by varchar, started_at timestamptz, finished_at timestamptz, report varchar, labour_hours numeric, labour_cost numeric, parts_cost numeric, external_cost numeric, total_cost numeric, submitted_by varchar, submitted_at timestamptz, accepted_by varchar, accepted_at timestamptz, acceptance_comment varchar, closed_by varchar, closed_at timestamptz, downtime_start timestamptz, downtime_end timestamptz, created_by varchar, created_at timestamptz, version bigint |

## Schéma `masterdata`

| Table | Colonnes |
|---|---|
| `data_owner` | object_type varchar, owner_role varchar, mandatory_fields varchar, governance_rule varchar |
| `item` | id uuid, company_id uuid, code varchar, name_fr varchar, name_ar varchar, family_id uuid, item_type varchar, stock_uom varchar, sales_uom varchar, weight_uom varchar, catch_weight boolean, nominal_weight numeric, weight_tolerance_pct numeric, storage_condition varchar, temp_min numeric, temp_max numeric, shelf_life_days integer, shelf_life_type varchar, lot_managed boolean, picking_policy varchar, vat_code varchar, account_category varchar, status varchar, submitted_by varchar, validated_by varchar, validated_at timestamptz, block_reason varchar, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `item_barcode` | id uuid, item_id uuid, code varchar, kind varchar |
| `item_family` | id uuid, company_id uuid, parent_id uuid, code varchar, name_fr varchar, name_ar varchar, path varchar, depth integer, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `item_packaging` | item_id uuid, level_no integer, name varchar, quantity_per_parent numeric, uom varchar, gtin varchar |
| `location` | id uuid, zone_id uuid, code varchar, aisle varchar, bay varchar, level_code varchar, capacity_pallets integer, capacity_kg numeric, capacity_m3 numeric, active boolean, blocked boolean, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `partner` | id uuid, company_id uuid, code varchar, legal_name varchar, legal_form varchar, roles varchar, rc varchar, nif varchar, nis varchar, ai varchar, currency varchar, payment_terms_days integer, credit_limit numeric, price_group varchar, sales_rep varchar, status varchar, validated_by varchar, validated_at timestamptz, block_reason varchar, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `partner_address` | id uuid, partner_id uuid, kind varchar, line1 varchar, wilaya varchar, commune varchar, postal_code varchar, country varchar |
| `partner_bank_account` | id uuid, partner_id uuid, bank_name varchar, rib varchar, iban varchar, swift varchar, currency varchar, status varchar, entered_by varchar, entered_at timestamptz, callback_by varchar, callback_at timestamptz, callback_note varchar, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `partner_contact` | id uuid, partner_id uuid, full_name varchar, job_title varchar, phone varchar, email varchar |
| `storage_zone` | id uuid, warehouse_id uuid, code varchar, name varchar, kind varchar, temperature_class varchar, temp_min numeric, temp_max numeric, cold_room_number integer, active boolean, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `uom` | id uuid, code varchar, name_fr varchar, name_ar varchar, name_en varchar, kind varchar, decimals integer, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `uom_conversion` | id uuid, from_uom varchar, to_uom varchar, factor numeric, item_id uuid, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `warehouse` | id uuid, company_id uuid, site_id uuid, code varchar, name varchar, kind varchar, active boolean, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |

## Schéma `payroll`

| Table | Colonnes |
|---|---|
| `pay_item` | company_id uuid, code varchar, name varchar, kind varchar, contributory boolean, taxable boolean, hourly boolean |
| `payroll_run` | id uuid, company_id uuid, number varchar, period date, status varchar, headcount integer, gross_total numeric, cnas_employee numeric, cnas_employer numeric, irg_total numeric, net_total numeric, previous_gross numeric, variation_pct numeric, justification varchar, computed_by varchar, computed_at timestamptz, validated_by varchar, validated_at timestamptz, paid_by varchar, paid_at timestamptz, version bigint |
| `payslip` | id uuid, run_id uuid, employee_id uuid, matricule varchar, full_name varchar, cost_center varchar, base_salary numeric, unpaid_days numeric, gross numeric, cnas_base numeric, cnas_employee numeric, taxable numeric, irg numeric, net numeric, cnas_employer numeric, cnas_number varchar, bank_rib varchar |
| `payslip_line` | payslip_id uuid, seq integer, code varchar, label varchar, base numeric, rate numeric, amount numeric |
| `tax_bracket` | id uuid, company_id uuid, valid_from date, lower_bound numeric, upper_bound numeric, rate numeric |
| `variable_element` | id uuid, company_id uuid, employee_id uuid, period date, item_code varchar, quantity numeric, amount numeric, comment varchar, recorded_by varchar, recorded_at timestamptz |

## Schéma `planning`

| Table | Colonnes |
|---|---|
| `forecast` | id uuid, company_id uuid, item_id uuid, period date, qty numeric, entered_by varchar, updated_at timestamptz |
| `mrp_run` | id uuid, company_id uuid, number varchar, horizon_to date, status varchar, stale_forecasts integer, overloaded_days integer, run_by varchar, run_at timestamptz, validated_by varchar, validated_at timestamptz, override_reason varchar |
| `planned_order` | id uuid, run_id uuid, item_id uuid, kind varchar, gross numeric, available numeric, scheduled numeric, qty numeric, due_date date, bom_id uuid, workcenter_id uuid, load_hours numeric, production_order_id uuid |

## Schéma `platform`

| Table | Colonnes |
|---|---|
| `access_request` | id uuid, username varchar, role_code varchar, scope_type varchar, scope_value varchar, valid_from date, valid_to date, reason varchar, status varchar, requested_by varchar, requested_at timestamptz, decided_by varchar, decided_at timestamptz, decision_comment varchar, assignment_id uuid, version bigint |
| `access_review_campaign` | id uuid, name varchar, status varchar, opened_by varchar, closed_by varchar, closed_at timestamptz, minutes text, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `access_review_item` | id uuid, campaign_id uuid, assignment_id uuid, username varchar, role_code varchar, scope varchar, reviewer varchar, conflicts varchar, decision varchar, decided_by varchar, decided_at timestamptz, comment varchar, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `app_role` | id uuid, code varchar, label_fr varchar, label_ar varchar, label_en varchar, system_role boolean, mfa_required boolean, active boolean, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `audit_log` | seq bigint, id uuid, occurred_at timestamptz, actor varchar, client_ip varchar, company_id uuid, module varchar, entity_type varchar, entity_id varchar, action varchar, before_state jsonb, after_state jsonb, diff jsonb, reason varchar, prev_hash varchar, hash varchar |
| `audit_verification` | id uuid, verified_at timestamptz, entries bigint, valid boolean, first_broken_seq bigint, message varchar |
| `backup_run` | id uuid, number varchar, kind varchar, target varchar, started_at timestamptz, ended_at timestamptz, status varchar, size_bytes bigint, sha256 varchar, encrypted boolean, detail varchar, reported_by varchar, verified_at timestamptz, verified_by varchar, verification varchar, created_at timestamptz |
| `company` | id uuid, code varchar, name varchar, currency varchar, timezone varchar, weekend_days varchar, fiscal_year_start_month integer, country varchar, active boolean, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `control_rule` | id uuid, code varchar, company_id uuid, mode varchar, threshold numeric, description varchar, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `deployment` | id uuid, environment varchar, app_version varchar, git_commit varchar, build_time timestamptz, migrations varchar, started_at timestamptz, started_by varchar |
| `document` | id uuid, company_id uuid, entity_type varchar, entity_id varchar, doc_type varchar, title varchar, current_version integer, retention_until date, legal_hold boolean, search_vector tsvector, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `document_version` | id uuid, document_id uuid, version_no integer, filename varchar, content_type varchar, size_bytes bigint, sha256 varchar, storage_key varchar, extracted_text text, uploaded_by varchar, uploaded_at timestamptz |
| `dr_exercise` | id uuid, number varchar, scenario varchar, backup_id uuid, incident_at timestamptz, restored_at timestamptz, rto_minutes integer, rpo_minutes integer, rto_target integer, rpo_target integer, audit_chain_ok boolean, data_checks_ok boolean, findings varchar, status varchar, performed_by varchar, performed_at timestamptz, validated_by varchar, validated_at timestamptz, validation_comment varchar, version bigint |
| `event_publication` | id uuid, listener_id text, event_type text, serialized_event text, publication_date timestamptz, completion_date timestamptz |
| `export_log` | id uuid, actor varchar, object_type varchar, format varchar, row_count integer, filters varchar, exported_at timestamptz |
| `favorite` | id uuid, owner varchar, entity_type varchar, entity_id varchar, label varchar, link varchar, created_at timestamptz |
| `helpdesk_comment` | id uuid, ticket_id uuid, author varchar, body text, created_at timestamptz |
| `helpdesk_ticket` | id uuid, number varchar, title varchar, description text, priority varchar, category varchar, status varchar, requester varchar, assignee varchar, sla_due_at timestamptz, escalated boolean, resolved_at timestamptz, resolution text, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `holiday` | id uuid, company_id uuid, holiday_date date, label varchar, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `import_job` | id uuid, object_type varchar, filename varchar, mode varchar, status varchar, total_rows integer, created_rows integer, updated_rows integer, unchanged_rows integer, rejected_rows integer, file_sha256 varchar, company_id uuid, started_by varchar, started_at timestamptz, finished_at timestamptz |
| `import_rejection` | id uuid, job_id uuid, row_number integer, field varchar, message varchar, raw_row varchar |
| `job_run` | id uuid, job_name varchar, started_at timestamptz, finished_at timestamptz, status varchar, message varchar |
| `login_event` | id uuid, username varchar, session_id varchar, event_type varchar, auth_time timestamptz, amr varchar, acr varchar, mfa boolean, client_id varchar, ip_address varchar, user_agent varchar, occurred_at timestamptz |
| `notification` | id uuid, recipient varchar, category varchar, title varchar, body varchar, link varchar, read_at timestamptz, emailed boolean, created_at timestamptz |
| `number_sequence` | id uuid, company_id uuid, document_type varchar, period_key varchar, site_code varchar, next_value bigint |
| `numbering_format` | id uuid, company_id uuid, document_type varchar, pattern varchar, reset_policy varchar, per_site boolean, gapless boolean, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `parameter` | id uuid, param_key varchar, company_id uuid, value_type varchar, param_value varchar, valid_from date, description varchar, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `permission` | code varchar, module varchar, description varchar |
| `reversibility_export` | id uuid, number varchar, company_id uuid, reason varchar, status varchar, requested_by varchar, requested_at timestamptz, validated_by varchar, validated_at timestamptz, document_id uuid, manifest text, sha256 varchar, tables_count integer, rows_count bigint, downloads integer, version bigint |
| `role_assignment` | id uuid, user_id uuid, role_id uuid, scope_type varchar, scope_value varchar, valid_from date, valid_to date, sod_override_id uuid, revoked boolean, revoked_reason varchar, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint, expired_at timestamptz |
| `role_permission` | role_id uuid, pattern varchar |
| `saved_view` | id uuid, owner varchar, list_key varchar, name varchar, definition jsonb, shared boolean, is_default boolean, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `seed_history` | installed_rank integer, version varchar, description varchar, type varchar, script varchar, checksum integer, installed_by varchar, installed_on timestamptz, execution_time integer, success boolean |
| `shedlock` | name varchar, lock_until timestamptz, locked_at timestamptz, locked_by varchar |
| `site` | id uuid, company_id uuid, code varchar, name varchar, kind varchar, wilaya varchar, commune varchar, address varchar, active boolean, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `sod_execution_rule` | code varchar, process varchar, description varchar, active boolean |
| `sod_override` | id uuid, user_id uuid, role_id uuid, scope_type varchar, scope_value varchar, rule_codes varchar, justification varchar, status varchar, requested_by varchar, decided_by varchar, decided_at timestamptz, valid_to date, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `sod_rule` | id uuid, code varchar, process varchar, description varchar, permission_a varchar, permission_b varchar, severity varchar, active boolean, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `transport_log` | id uuid, direction varchar, package_version varchar, source_environment varchar, sha256 varchar, summary varchar, actor varchar, occurred_at timestamptz |
| `user_account` | id uuid, username varchar, display_name varchar, email varchar, subject varchar, manager_username varchar, valid_from date, valid_to date, active boolean, locale varchar, last_login_at timestamptz, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `webhook_subscription` | id uuid, name varchar, url varchar, event_types varchar, secret varchar, active boolean, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `workflow_definition` | id uuid, company_id uuid, document_type varchar, name varchar, active boolean, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `workflow_delegation` | id uuid, delegator varchar, delegate varchar, role_code varchar, valid_from date, valid_to date, reason varchar, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `workflow_instance` | id uuid, definition_id uuid, company_id uuid, document_type varchar, document_id varchar, document_label varchar, amount numeric, attributes jsonb, status varchar, initiator varchar, current_sequence integer, completed_at timestamptz, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |
| `workflow_step` | id uuid, definition_id uuid, sequence_no integer, name varchar, approver_role varchar, min_amount numeric, max_amount numeric, condition_attribute varchar, condition_values varchar, escalation_hours integer, escalation_role varchar |
| `workflow_task` | id uuid, instance_id uuid, step_id uuid, sequence_no integer, step_name varchar, approver_role varchar, status varchar, due_at timestamptz, escalated boolean, decided_by varchar, on_behalf_of varchar, decided_at timestamptz, comment varchar, signature varchar, created_at timestamptz, created_by varchar, updated_at timestamptz, updated_by varchar, version bigint |

## Schéma `pos`

| Table | Colonnes |
|---|---|
| `register` | id uuid, company_id uuid, code varchar, name varchar, location_id uuid, customer_id uuid, cash_account varchar, cost_center varchar, active boolean |
| `session` | id uuid, company_id uuid, register_id uuid, number varchar, cashier varchar, status varchar, opened_at timestamptz, opening_float numeric, closed_at timestamptz, counted_cash numeric, expected_cash numeric, variance numeric, variance_reason varchar, validated_by varchar, validated_at timestamptz, entry_numbers varchar, version bigint |
| `ticket` | id uuid, session_id uuid, number varchar, sold_at timestamptz, net numeric, vat numeric, gross numeric, cost numeric, payment varchar, client_ref varchar, created_by varchar |
| `ticket_line` | id uuid, ticket_id uuid, item_id uuid, lot_id uuid, qty_primary numeric, qty_secondary numeric, unit_price numeric, net numeric, vat_code varchar, vat numeric, revenue_account varchar, cost numeric, stock_account varchar |

## Schéma `production`

| Table | Colonnes |
|---|---|
| `bom` | id uuid, company_id uuid, code varchar, name varchar, kind varchar, item_id uuid, base_qty numeric, version integer, status varchar, created_by varchar, created_at timestamptz, validated_by varchar, validated_at timestamptz |
| `bom_line` | id uuid, bom_id uuid, item_id uuid, role varchar, qty_per_base numeric, weight_ratio numeric, cost_share numeric, critical boolean |
| `bom_operation` | id uuid, bom_id uuid, seq integer, name varchar, workcenter_id uuid, minutes_per_base numeric |
| `consumption` | id uuid, order_id uuid, item_id uuid, lot_id uuid, lot_number varchar, qty_primary numeric, qty_secondary numeric, value numeric, consumed_by varchar, consumed_at timestamptz |
| `declaration` | id uuid, order_id uuid, kind varchar, item_id uuid, lot_id uuid, lot_number varchar, qty_primary numeric, qty_secondary numeric, value numeric, minutes integer, reason varchar, declared_by varchar, declared_at timestamptz |
| `order_line` | id uuid, order_id uuid, item_id uuid, role varchar, required_primary numeric, weight_ratio numeric, cost_share numeric, critical boolean, done_primary numeric, done_secondary numeric, done_value numeric |
| `production_order` | id uuid, company_id uuid, number varchar, bom_id uuid, item_id uuid, kind varchar, qty_planned numeric, status varchar, planned_start date, planned_end date, workcenter_id uuid, cost_center varchar, source varchar, created_by varchar, created_at timestamptz, released_by varchar, released_at timestamptz, completed_by varchar, completed_at timestamptz, closed_by varchar, closed_at timestamptz, input_weight numeric, output_weight numeric, scrap_weight numeric, consumed_value numeric, output_value numeric, variance numeric, yield_pct numeric, standard_yield_pct numeric, version bigint, subcontractor_id uuid, service_unit_price numeric, service_value numeric, subcontract_reference varchar |
| `scale` | id uuid, company_id uuid, code varchar, name varchar, workcenter_id uuid, capacity_kg numeric, calibrated_on date, calibration_days integer, active boolean, created_by varchar, created_at timestamptz |
| `scale_reading` | id uuid, scale_id uuid, gross_kg numeric, tare_kg numeric, net_kg numeric, stable boolean, read_at timestamptz, recorded_by varchar, used_by varchar, used_at timestamptz |
| `workcenter` | id uuid, company_id uuid, code varchar, name varchar, hours_per_day numeric, cost_per_hour numeric, active boolean |

## Schéma `purchasing`

| Table | Colonnes |
|---|---|
| `account_determination` | determination_key varchar, receipt_account varchar, label varchar |
| `contract` | id uuid, company_id uuid, number varchar, supplier_id uuid, title varchar, valid_from date, valid_to date, status varchar, terms varchar, alert_days integer, created_by varchar, created_at timestamptz, validated_by varchar |
| `contract_price` | contract_id uuid, item_id uuid, unit_price numeric, discount_pct numeric, min_qty numeric |
| `po_line` | id uuid, po_id uuid, line_no integer, requisition_line_id uuid, item_id uuid, description varchar, qty_primary numeric, qty_secondary numeric, unit_price numeric, price_basis varchar, vat_code varchar, receipt_account varchar, received_primary numeric, received_secondary numeric, accepted_primary numeric, accepted_secondary numeric, invoiced_primary numeric, invoiced_secondary numeric |
| `price_history` | id uuid, company_id uuid, item_id uuid, supplier_id uuid, price_date date, unit_price numeric, currency varchar, source varchar, reference varchar |
| `purchase_order` | id uuid, company_id uuid, number varchar, revision integer, supplier_id uuid, requisition_id uuid, rfq_id uuid, contract_id uuid, currency varchar, order_date date, expected_date date, status varchar, total_net numeric, buyer varchar, supplier_confirmed_at timestamptz, created_at timestamptz, version bigint |
| `receipt` | id uuid, company_id uuid, number varchar, po_id uuid, delivered_at timestamptz, recorded_at timestamptz, receiver varchar, delivery_note varchar, late_warning varchar, entry_number varchar |
| `receipt_line` | id uuid, receipt_id uuid, po_line_id uuid, qty_primary numeric, qty_secondary numeric, lot_number varchar, expiry_date date, location_id uuid, quality_status varchar, quality_decided_by varchar, quality_note varchar, value numeric |
| `requisition` | id uuid, company_id uuid, number varchar, requester varchar, cost_center varchar, needed_by date, description varchar, justification varchar, status varchar, estimated_total numeric, created_at timestamptz, submitted_at timestamptz, approved_at timestamptz, version bigint |
| `requisition_line` | id uuid, requisition_id uuid, line_no integer, item_id uuid, description varchar, specifications varchar, qty_primary numeric, qty_secondary numeric, estimated_price numeric |
| `rfq` | id uuid, company_id uuid, number varchar, requisition_id uuid, deadline date, status varchar, buyer varchar, awarded_quote_id uuid, decision_reason varchar, created_at timestamptz |
| `rfq_quote` | id uuid, rfq_id uuid, supplier_id uuid, supplier_reference varchar, received_at date, delivery_days integer, valid_until date, total numeric, document_id uuid, no_conflict_declared_by varchar, created_at timestamptz |
| `rfq_quote_line` | quote_id uuid, requisition_line_id uuid, unit_price numeric |
| `supplier_evaluation` | id uuid, company_id uuid, supplier_id uuid, period_from date, period_to date, on_time_pct numeric, quantity_pct numeric, quality_pct numeric, invoice_pct numeric, manual_score numeric, score numeric, grade varchar, comment varchar, evaluated_by varchar, evaluated_at timestamptz |
| `supplier_invoice` | id uuid, company_id uuid, number varchar, kind varchar, credited_invoice_id uuid, supplier_id uuid, supplier_number varchar, po_id uuid, invoice_date date, due_date date, net numeric, vat numeric, gross numeric, received_value numeric, max_deviation_pct numeric, match_status varchar, match_details varchar, status varchar, exception_approved_by varchar, exception_reason varchar, recorded_by varchar, recorded_at timestamptz, bap_by varchar, bap_at timestamptz, entry_number varchar, document_id uuid, version bigint |
| `supplier_invoice_line` | invoice_id uuid, po_line_id uuid, qty_primary numeric, qty_secondary numeric, unit_price numeric, net numeric, vat numeric, received_value numeric, deviation_pct numeric |

## Schéma `quality`

| Table | Colonnes |
|---|---|
| `audit` | id uuid, company_id uuid, number varchar, kind varchar, scope varchar, partner_id uuid, planned_date date, lead_auditor varchar, status varchar, report varchar, created_by varchar, created_at timestamptz, reported_at timestamptz, closed_by varchar, closed_at timestamptz |
| `audit_finding` | id uuid, audit_id uuid, seq integer, severity varchar, requirement varchar, description varchar, capa_id uuid, recorded_by varchar, recorded_at timestamptz |
| `capa` | id uuid, company_id uuid, number varchar, kind varchar, nonconformity_id uuid, finding_id uuid, title varchar, method varchar, root_cause varchar, owner varchar, status varchar, created_by varchar, created_at timestamptz, plan_validated_by varchar, plan_validated_at timestamptz, implemented_by varchar, implemented_at timestamptz, effectiveness_due date, effectiveness_by varchar, effectiveness_at timestamptz, effectiveness_comment varchar, version bigint |
| `capa_action` | id uuid, capa_id uuid, seq integer, description varchar, owner varchar, due_date date, done_by varchar, done_at timestamptz, evidence varchar |
| `control_plan` | id uuid, company_id uuid, code varchar, version integer, name varchar, item_id uuid, trigger_kind varchar, sample_size integer, status varchar, created_by varchar, created_at timestamptz, validated_by varchar, validated_at timestamptz |
| `haccp_ccp` | id uuid, company_id uuid, code varchar, step varchar, hazard varchar, parameter varchar, unit varchar, limit_min numeric, limit_max numeric, frequency_minutes integer, location_id uuid, corrective_action varchar, status varchar, created_by varchar, created_at timestamptz, validated_by varchar, validated_at timestamptz, last_alert_at timestamptz |
| `haccp_record` | id uuid, ccp_id uuid, measured_value numeric, within_limits boolean, lot_number varchar, comment varchar, recorded_by varchar, recorded_at timestamptz, nonconformity_id uuid, verified_by varchar, verified_at timestamptz |
| `inspection` | id uuid, company_id uuid, number varchar, plan_id uuid, lot_id uuid, item_id uuid, lot_number varchar, origin varchar, origin_ref varchar, sample_size integer, status varchar, sampled_by varchar, sampled_at timestamptz, measured_by varchar, conform boolean, decided_by varchar, decided_at timestamptz, decision_comment varchar, created_at timestamptz, version bigint |
| `inspection_result` | id uuid, inspection_id uuid, characteristic_id uuid, measured_value numeric, attribute_ok boolean, conform boolean, instrument_id uuid, reagent_lot varchar, recorded_by varchar, recorded_at timestamptz |
| `instrument` | id uuid, company_id uuid, code varchar, name varchar, calibrated_on date, calibration_days integer, active boolean, created_by varchar, created_at timestamptz |
| `nonconformity` | id uuid, company_id uuid, number varchar, source varchar, source_ref varchar, lot_id uuid, item_id uuid, lot_number varchar, title varchar, description varchar, severity varchar, status varchar, declared_by varchar, declared_at timestamptz, disposition varchar, disposition_reason varchar, disposition_by varchar, disposition_at timestamptz, value_estimate numeric, finance_by varchar, finance_at timestamptz, cost_center varchar, executive_by varchar, executive_at timestamptz, scrap_value numeric, closed_by varchar, closed_at timestamptz, version bigint |
| `plan_characteristic` | id uuid, plan_id uuid, seq integer, name varchar, kind varchar, unit varchar, min_value numeric, max_value numeric, method varchar, instrument_required boolean, reagent_required boolean, critical boolean |
| `quality_document` | id uuid, company_id uuid, code varchar, version integer, title varchar, kind varchar, status varchar, review_months integer, created_by varchar, created_at timestamptz, approved_by varchar, approved_at timestamptz, review_due date |

## Schéma `sales`

| Table | Colonnes |
|---|---|
| `allocation` | id uuid, order_id uuid, pick_list_id uuid, created_at timestamptz |
| `analysis_run` | id uuid, company_id uuid, number varchar, view_id uuid, dimension varchar, date_from date, date_to date, revenue numeric, cost numeric, margin numeric, posted_revenue numeric, other_revenue numeric, difference numeric, reconciled boolean, unposted varchar, rows_count integer, rows_json text, sha256 varchar, status varchar, run_by varchar, run_at timestamptz, frozen_by varchar, frozen_at timestamptz, version bigint |
| `analysis_view` | id uuid, company_id uuid, code varchar, name varchar, dimension varchar, compare_previous boolean, low_margin_pct numeric, created_by varchar, created_at timestamptz, updated_by varchar, updated_at timestamptz, version bigint |
| `credit_note` | id uuid, company_id uuid, number varchar, invoice_id uuid, customer_id uuid, reason varchar, status varchar, net numeric, vat numeric, gross numeric, created_by varchar, created_at timestamptz, validated_by varchar, validated_at timestamptz, entry_number varchar, version bigint |
| `credit_note_line` | id uuid, credit_note_id uuid, invoice_line_id uuid, qty_primary numeric, net numeric, vat numeric |
| `customer_receipt` | id uuid, company_id uuid, number varchar, customer_id uuid, receipt_date date, amount numeric, method varchar, bank_account varchar, reference varchar, stamp numeric, entry_number varchar, lettering varchar, created_by varchar, created_at timestamptz |
| `delivery` | id uuid, company_id uuid, number varchar, order_id uuid, customer_id uuid, pick_list_id uuid, status varchar, shipped_at timestamptz, cost_value numeric, pod_signed_by varchar, pod_recorded_by varchar, pod_at timestamptz, pod_remarks varchar, trip_id uuid |
| `delivery_line` | id uuid, delivery_id uuid, order_line_id uuid, item_id uuid, lot_id uuid, lot_number varchar, qty_primary numeric, qty_secondary numeric, accepted_primary numeric, invoiced boolean |
| `discount_rule` | id uuid, company_id uuid, price_group varchar, item_id uuid, max_pct numeric, valid_from date, valid_to date, created_by varchar, created_at timestamptz |
| `dunning` | id uuid, company_id uuid, invoice_id uuid, level integer, kind varchar, sent_at timestamptz |
| `invoice` | id uuid, company_id uuid, number varchar, customer_id uuid, order_id uuid, invoice_date date, due_date date, net numeric, vat numeric, stamp numeric, gross numeric, credited numeric, paid numeric, status varchar, entry_number varchar, created_by varchar, created_at timestamptz, version bigint |
| `invoice_line` | id uuid, invoice_id uuid, delivery_line_id uuid, order_line_id uuid, item_id uuid, qty_primary numeric, qty_secondary numeric, unit_price numeric, discount_pct numeric, net numeric, vat_code varchar, vat numeric, revenue_account varchar |
| `order_line` | id uuid, order_id uuid, line_no integer, item_id uuid, qty_primary numeric, qty_secondary numeric, list_price numeric, unit_price numeric, price_basis varchar, discount_pct numeric, promotion_code varchar, vat_code varchar, net numeric, allocated_primary numeric, delivered_primary numeric, delivered_secondary numeric, invoiced_primary numeric |
| `price` | price_list_id uuid, item_id uuid, unit_price numeric, price_basis varchar |
| `price_list` | id uuid, company_id uuid, code varchar, name varchar, price_group varchar, customer_id uuid, currency varchar, valid_from date, valid_to date, status varchar, created_by varchar, created_at timestamptz, approved_by varchar, approved_at timestamptz, version bigint |
| `promotion` | id uuid, company_id uuid, code varchar, label varchar, item_id uuid, pct numeric, valid_from date, valid_to date, created_by varchar, created_at timestamptz |
| `sales_order` | id uuid, company_id uuid, number varchar, customer_id uuid, channel varchar, status varchar, order_date date, requested_date date, delivery_address varchar, cost_center varchar, customer_reference varchar, total_net numeric, total_vat numeric, total_gross numeric, block_reason varchar, discount_approved_by varchar, credit_released_by varchar, credit_release_reason varchar, created_by varchar, created_at timestamptz, confirmed_at timestamptz, version bigint |

## Schéma `supplierportal`

| Table | Colonnes |
|---|---|
| `invoice_submission` | id uuid, company_id uuid, partner_id uuid, po_id uuid, supplier_number varchar, invoice_date date, amount numeric, document_id uuid, status varchar, submitted_by varchar, submitted_at timestamptz, processed_by varchar, processed_at timestamptz, note varchar |
| `portal_account` | username varchar, company_id uuid, partner_id uuid, active boolean, granted_by varchar, granted_at timestamptz, revoked_by varchar, revoked_at timestamptz |

## Schéma `tax`

| Table | Colonnes |
|---|---|
| `tax_declaration` | id uuid, company_id uuid, form varchar, period_from date, period_to date, status varchar, content jsonb, created_by varchar, created_at timestamptz, settlement_entry_id uuid |
| `tax_definition` | code varchar, kind varchar, label_fr varchar, label_ar varchar, account_number varchar, active boolean, note varchar, created_at timestamptz, updated_at timestamptz |
| `tax_rate` | id uuid, tax_code varchar, valid_from date, rate numeric, brackets jsonb, minimum numeric, maximum numeric, marginal boolean, legal_reference varchar, created_by varchar, created_at timestamptz |

## Schéma `treasury`

| Table | Colonnes |
|---|---|
| `bank_account` | id uuid, company_id uuid, code varchar, bank_name varchar, rib varchar, iban varchar, currency varchar, gl_account varchar, active boolean, created_by varchar, created_at timestamptz |
| `bank_statement` | id uuid, bank_account_id uuid, statement_date date, opening_balance numeric, closing_balance numeric, filename varchar, sha256 varchar, imported_by varchar, imported_at timestamptz |
| `cash_box` | id uuid, company_id uuid, code varchar, label varchar, gl_account varchar, site_id uuid |
| `forecast_line` | id uuid, company_id uuid, forecast_date date, amount numeric, category varchar, label varchar, created_by varchar, created_at timestamptz |
| `negotiable_instrument` | id uuid, company_id uuid, kind varchar, direction varchar, number varchar, bank varchar, partner_id uuid, amount numeric, due_date date, status varchar, created_by varchar, created_at timestamptz |
| `payment_order` | id uuid, company_id uuid, number varchar, bank_account_id uuid, execution_date date, status varchar, total numeric, created_by varchar, created_at timestamptz, signer1 varchar, signed1_at timestamptz, signer2 varchar, signed2_at timestamptz, executed_by varchar, executed_at timestamptz, transfer_file_sha256 varchar, version bigint |
| `payment_order_line` | id uuid, order_id uuid, partner_id uuid, partner_name varchar, rib varchar, rib_entered_by varchar, amount numeric, reference text, open_item_line_id uuid, rib_warning varchar |
| `payment_order_line_item` | line_id uuid, open_item_line_id uuid |
| `signatory_mandate` | id uuid, bank_account_id uuid, username varchar, max_amount numeric, valid_from date, valid_to date, created_by varchar, created_at timestamptz |
| `statement_format` | code varchar, label varchar, delimiter varchar, skip_lines integer, date_column integer, date_pattern varchar, label_column integer, reference_column integer, amount_column integer, debit_column integer, credit_column integer, decimal_comma boolean |
| `statement_line` | id uuid, statement_id uuid, bank_account_id uuid, operation_date date, label varchar, reference varchar, amount numeric, status varchar, ledger_line_id uuid, matched_by varchar, matched_at timestamptz, match_rule varchar |

## Schéma `warehouse`

| Table | Colonnes |
|---|---|
| `logistic_label` | id uuid, company_id uuid, sscc varchar, item_id uuid, lot_id uuid, lot_number varchar, expiry_date date, qty_primary numeric, net_weight numeric, gs1_data varchar, printed_by varchar, printed_at timestamptz |
| `pick_line` | id uuid, pick_list_id uuid, item_id uuid, lot_id uuid, lot_number varchar, from_location uuid, reserved_primary numeric, picked_primary numeric, picked_secondary numeric, picked_by varchar, picked_at timestamptz, controlled_primary numeric, controlled_secondary numeric, sscc varchar |
| `pick_list` | id uuid, company_id uuid, number varchar, source_type varchar, source_id varchar, customer_ref varchar, dock_location uuid, cross_dock boolean, status varchar, created_by varchar, created_at timestamptz, controlled_by varchar, controlled_at timestamptz, shipped_by varchar, shipped_at timestamptz, shipped_value numeric, version bigint |
| `putaway_rule` | id uuid, company_id uuid, priority integer, storage_condition varchar, item_type varchar, warehouse_id uuid, zone_code varchar, active boolean, created_by varchar, created_at timestamptz |
| `task` | id uuid, company_id uuid, number varchar, kind varchar, status varchar, item_id uuid, lot_id uuid, from_location uuid, to_location uuid, qty_primary numeric, qty_secondary numeric, pick_line_id uuid, source_type varchar, source_id varchar, assigned_to varchar, done_location uuid, done_by varchar, done_at timestamptz, client_ref varchar, created_at timestamptz, version bigint |


## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
