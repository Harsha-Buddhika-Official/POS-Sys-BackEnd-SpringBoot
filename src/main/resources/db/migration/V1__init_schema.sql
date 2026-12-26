--
-- PostgreSQL database dump
--

-- Dumped from database version 15.19
-- Dumped by pg_dump version 15.19

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: categories; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.categories (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    name character varying(100) NOT NULL,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    CONSTRAINT chk_categories_status CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying])::text[])))
);


--
-- Name: customers; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.customers (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    name character varying(150) NOT NULL,
    phone character varying(30),
    email character varying(150),
    address character varying(255),
    created_at timestamp without time zone DEFAULT now() NOT NULL,
    updated_at timestamp without time zone DEFAULT now() NOT NULL,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    CONSTRAINT chk_customers_status CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying])::text[])))
);


--
-- Name: invoice_counters; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.invoice_counters (
    counter_date date NOT NULL,
    last_number integer NOT NULL,
    CONSTRAINT invoice_counters_last_number_check CHECK ((last_number >= 0))
);


--
-- Name: payments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payments (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    sale_id uuid NOT NULL,
    method character varying(20) NOT NULL,
    amount numeric(19,2) NOT NULL,
    status character varying(20) DEFAULT 'COMPLETED'::character varying NOT NULL,
    reference_no character varying(100),
    created_at timestamp without time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_payments_amount_pos CHECK ((amount > (0)::numeric)),
    CONSTRAINT chk_payments_method CHECK (((method)::text = ANY ((ARRAY['CASH'::character varying, 'CARD'::character varying, 'OTHER'::character varying])::text[]))),
    CONSTRAINT chk_payments_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'COMPLETED'::character varying, 'FAILED'::character varying])::text[])))
);


--
-- Name: products; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.products (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    sku character varying(50) NOT NULL,
    barcode character varying(50),
    name character varying(150) NOT NULL,
    description character varying(500),
    category_id uuid NOT NULL,
    cost_price numeric(19,2) NOT NULL,
    selling_price numeric(19,2) NOT NULL,
    stock_quantity integer DEFAULT 0 NOT NULL,
    minimum_stock integer DEFAULT 0 NOT NULL,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    created_at timestamp without time zone DEFAULT now() NOT NULL,
    updated_at timestamp without time zone DEFAULT now() NOT NULL,
    image_url character varying(500),
    CONSTRAINT chk_products_minimum_stock_nonneg CHECK ((minimum_stock >= 0)),
    CONSTRAINT chk_products_prices_nonneg CHECK (((cost_price >= (0)::numeric) AND (selling_price >= (0)::numeric))),
    CONSTRAINT chk_products_status CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying])::text[]))),
    CONSTRAINT chk_products_stock_nonneg CHECK ((stock_quantity >= 0))
);


--
-- Name: receipt_prints; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.receipt_prints (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    sale_id uuid NOT NULL,
    printed_by uuid NOT NULL,
    print_type character varying(20) DEFAULT 'ORIGINAL'::character varying NOT NULL,
    printed_at timestamp without time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_receipt_prints_type CHECK (((print_type)::text = ANY ((ARRAY['ORIGINAL'::character varying, 'REPRINT'::character varying])::text[])))
);


--
-- Name: return_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.return_items (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    return_id uuid NOT NULL,
    sale_item_id uuid NOT NULL,
    quantity_returned integer NOT NULL,
    credited_amount numeric(19,2) NOT NULL,
    CONSTRAINT chk_return_items_credit_nonneg CHECK ((credited_amount >= (0)::numeric)),
    CONSTRAINT chk_return_items_qty_pos CHECK ((quantity_returned > 0))
);


--
-- Name: returns; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.returns (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    sale_id uuid NOT NULL,
    exchange_sale_id uuid NOT NULL,
    user_id uuid NOT NULL,
    reason character varying(30) NOT NULL,
    status character varying(20) DEFAULT 'COMPLETED'::character varying NOT NULL,
    total_credited_amount numeric(19,2) NOT NULL,
    created_at timestamp without time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_returns_credit_nonneg CHECK ((total_credited_amount >= (0)::numeric)),
    CONSTRAINT chk_returns_not_self CHECK ((sale_id <> exchange_sale_id)),
    CONSTRAINT chk_returns_reason CHECK (((reason)::text = ANY ((ARRAY['DEFECTIVE'::character varying, 'WRONG_ITEM'::character varying, 'CUSTOMER_CHANGED_MIND'::character varying, 'OTHER'::character varying])::text[]))),
    CONSTRAINT chk_returns_status CHECK (((status)::text = 'COMPLETED'::text))
);


--
-- Name: sale_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.sale_items (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    sale_id uuid NOT NULL,
    product_id uuid NOT NULL,
    quantity integer NOT NULL,
    returned_quantity integer DEFAULT 0 NOT NULL,
    unit_price numeric(19,2) NOT NULL,
    subtotal numeric(19,2) NOT NULL,
    product_name character varying(150) NOT NULL,
    product_sku character varying(50) NOT NULL,
    discount numeric(19,2) DEFAULT 0 NOT NULL,
    line_total numeric(19,2) NOT NULL,
    unit_cost numeric(19,2) NOT NULL,
    CONSTRAINT chk_sale_items_discount_range CHECK (((discount >= (0)::numeric) AND (discount <= subtotal))),
    CONSTRAINT chk_sale_items_line_total_math CHECK (((subtotal - discount) = line_total)),
    CONSTRAINT chk_sale_items_quantity_pos CHECK ((quantity > 0)),
    CONSTRAINT chk_sale_items_returned_range CHECK (((returned_quantity >= 0) AND (returned_quantity <= quantity))),
    CONSTRAINT chk_sale_items_subtotal_math CHECK ((((quantity)::numeric * unit_price) = subtotal)),
    CONSTRAINT chk_sale_items_unit_cost_nonneg CHECK ((unit_cost >= (0)::numeric))
);


--
-- Name: sales; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.sales (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    invoice_no character varying(50) NOT NULL,
    customer_id uuid,
    user_id uuid NOT NULL,
    shift_id uuid NOT NULL,
    subtotal numeric(19,2) NOT NULL,
    discount numeric(19,2) DEFAULT 0 NOT NULL,
    total numeric(19,2) NOT NULL,
    payment_status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    status character varying(20) DEFAULT 'COMPLETED'::character varying NOT NULL,
    created_at timestamp without time zone DEFAULT now() NOT NULL,
    updated_at timestamp without time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_sales_amounts_nonneg CHECK (((subtotal >= (0)::numeric) AND (discount >= (0)::numeric) AND (total >= (0)::numeric))),
    CONSTRAINT chk_sales_payment_status CHECK (((payment_status)::text = ANY ((ARRAY['PENDING'::character varying, 'PAID'::character varying, 'FAILED'::character varying])::text[]))),
    CONSTRAINT chk_sales_status CHECK (((status)::text = ANY ((ARRAY['COMPLETED'::character varying, 'VOIDED'::character varying])::text[]))),
    CONSTRAINT chk_sales_total_math CHECK (((subtotal - discount) = total))
);


--
-- Name: shifts; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.shifts (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    opening_cash numeric(19,2),
    closing_cash numeric(19,2),
    expected_cash numeric(19,2),
    status character varying(20) DEFAULT 'OPEN'::character varying NOT NULL,
    opened_at timestamp without time zone DEFAULT now() NOT NULL,
    closed_at timestamp without time zone,
    CONSTRAINT chk_shifts_status CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'CLOSED'::character varying])::text[])))
);


--
-- Name: stock_movements; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.stock_movements (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    product_id uuid NOT NULL,
    change_qty integer NOT NULL,
    reason character varying(20) NOT NULL,
    sale_id uuid,
    return_id uuid,
    created_by uuid NOT NULL,
    created_at timestamp without time zone DEFAULT now() NOT NULL,
    note character varying(255),
    CONSTRAINT chk_stock_movements_adjustment_note CHECK ((((reason)::text <> 'ADJUSTMENT'::text) OR ((note IS NOT NULL) AND (length(btrim((note)::text)) > 0)))),
    CONSTRAINT chk_stock_movements_change_nonzero CHECK ((change_qty <> 0)),
    CONSTRAINT chk_stock_movements_reason CHECK (((reason)::text = ANY ((ARRAY['INITIAL'::character varying, 'RESTOCK'::character varying, 'SALE'::character varying, 'RETURN'::character varying, 'ADJUSTMENT'::character varying])::text[]))),
    CONSTRAINT chk_stock_movements_reference CHECK (((((reason)::text = 'SALE'::text) AND (sale_id IS NOT NULL) AND (return_id IS NULL)) OR (((reason)::text = 'RETURN'::text) AND (return_id IS NOT NULL) AND (sale_id IS NULL)) OR (((reason)::text = ANY ((ARRAY['INITIAL'::character varying, 'RESTOCK'::character varying, 'ADJUSTMENT'::character varying])::text[])) AND (sale_id IS NULL) AND (return_id IS NULL))))
);


--
-- Name: store_settings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.store_settings (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    singleton boolean DEFAULT true NOT NULL,
    store_name character varying(150) NOT NULL,
    address character varying(255),
    phone character varying(30),
    cash_drawer_enabled boolean DEFAULT false NOT NULL,
    receipt_footer_text character varying(255),
    updated_at timestamp without time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_store_settings_singleton CHECK ((singleton = true))
);


--
-- Name: users; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.users (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    username character varying(50) NOT NULL,
    password_hash character varying(255) NOT NULL,
    full_name character varying(100) NOT NULL,
    role character varying(20) NOT NULL,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    created_at timestamp without time zone DEFAULT now() NOT NULL,
    updated_at timestamp without time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_users_role CHECK (((role)::text = ANY ((ARRAY['ADMIN'::character varying, 'CASHIER'::character varying])::text[]))),
    CONSTRAINT chk_users_status CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying])::text[])))
);


--
-- Name: categories categories_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.categories
    ADD CONSTRAINT categories_pkey PRIMARY KEY (id);


--
-- Name: customers customers_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customers
    ADD CONSTRAINT customers_pkey PRIMARY KEY (id);


--
-- Name: invoice_counters invoice_counters_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_counters
    ADD CONSTRAINT invoice_counters_pkey PRIMARY KEY (counter_date);


--
-- Name: payments payments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payments
    ADD CONSTRAINT payments_pkey PRIMARY KEY (id);


--
-- Name: products products_barcode_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.products
    ADD CONSTRAINT products_barcode_key UNIQUE (barcode);


--
-- Name: products products_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.products
    ADD CONSTRAINT products_pkey PRIMARY KEY (id);


--
-- Name: products products_sku_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.products
    ADD CONSTRAINT products_sku_key UNIQUE (sku);


--
-- Name: receipt_prints receipt_prints_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.receipt_prints
    ADD CONSTRAINT receipt_prints_pkey PRIMARY KEY (id);


--
-- Name: return_items return_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.return_items
    ADD CONSTRAINT return_items_pkey PRIMARY KEY (id);


--
-- Name: returns returns_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.returns
    ADD CONSTRAINT returns_pkey PRIMARY KEY (id);


--
-- Name: sale_items sale_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.sale_items
    ADD CONSTRAINT sale_items_pkey PRIMARY KEY (id);


--
-- Name: sales sales_invoice_no_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.sales
    ADD CONSTRAINT sales_invoice_no_key UNIQUE (invoice_no);


--
-- Name: sales sales_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.sales
    ADD CONSTRAINT sales_pkey PRIMARY KEY (id);


--
-- Name: shifts shifts_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.shifts
    ADD CONSTRAINT shifts_pkey PRIMARY KEY (id);


--
-- Name: stock_movements stock_movements_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stock_movements
    ADD CONSTRAINT stock_movements_pkey PRIMARY KEY (id);


--
-- Name: store_settings store_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.store_settings
    ADD CONSTRAINT store_settings_pkey PRIMARY KEY (id);


--
-- Name: store_settings store_settings_singleton_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.store_settings
    ADD CONSTRAINT store_settings_singleton_key UNIQUE (singleton);


--
-- Name: users users_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_pkey PRIMARY KEY (id);


--
-- Name: users users_username_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_username_key UNIQUE (username);


--
-- Name: idx_payments_sale_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_payments_sale_id ON public.payments USING btree (sale_id);


--
-- Name: idx_products_category_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_products_category_id ON public.products USING btree (category_id);


--
-- Name: idx_receipt_prints_sale_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_receipt_prints_sale_id ON public.receipt_prints USING btree (sale_id);


--
-- Name: idx_return_items_return_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_return_items_return_id ON public.return_items USING btree (return_id);


--
-- Name: idx_return_items_sale_item_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_return_items_sale_item_id ON public.return_items USING btree (sale_item_id);


--
-- Name: idx_returns_exchange_sale_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_returns_exchange_sale_id ON public.returns USING btree (exchange_sale_id);


--
-- Name: idx_returns_sale_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_returns_sale_id ON public.returns USING btree (sale_id);


--
-- Name: idx_sale_items_product_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_sale_items_product_id ON public.sale_items USING btree (product_id);


--
-- Name: idx_sale_items_sale_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_sale_items_sale_id ON public.sale_items USING btree (sale_id);


--
-- Name: idx_sales_created_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_sales_created_at ON public.sales USING btree (created_at);


--
-- Name: idx_sales_customer_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_sales_customer_id ON public.sales USING btree (customer_id);


--
-- Name: idx_sales_shift_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_sales_shift_id ON public.sales USING btree (shift_id);


--
-- Name: idx_sales_user_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_sales_user_id ON public.sales USING btree (user_id);


--
-- Name: idx_shifts_user_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_shifts_user_id ON public.shifts USING btree (user_id);


--
-- Name: idx_stock_movements_product_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_movements_product_id ON public.stock_movements USING btree (product_id);


--
-- Name: idx_stock_movements_return_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_movements_return_id ON public.stock_movements USING btree (return_id);


--
-- Name: idx_stock_movements_sale_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_movements_sale_id ON public.stock_movements USING btree (sale_id);


--
-- Name: ux_categories_name_lower; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_categories_name_lower ON public.categories USING btree (lower((name)::text));


--
-- Name: ux_customers_phone; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_customers_phone ON public.customers USING btree (phone) WHERE (phone IS NOT NULL);


--
-- Name: ux_receipt_prints_one_original; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_receipt_prints_one_original ON public.receipt_prints USING btree (sale_id) WHERE ((print_type)::text = 'ORIGINAL'::text);


--
-- Name: ux_shifts_one_open_per_user; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_shifts_one_open_per_user ON public.shifts USING btree (user_id) WHERE ((status)::text = 'OPEN'::text);


--
-- Name: payments payments_sale_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payments
    ADD CONSTRAINT payments_sale_id_fkey FOREIGN KEY (sale_id) REFERENCES public.sales(id);


--
-- Name: products products_category_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.products
    ADD CONSTRAINT products_category_id_fkey FOREIGN KEY (category_id) REFERENCES public.categories(id);


--
-- Name: receipt_prints receipt_prints_printed_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.receipt_prints
    ADD CONSTRAINT receipt_prints_printed_by_fkey FOREIGN KEY (printed_by) REFERENCES public.users(id);


--
-- Name: receipt_prints receipt_prints_sale_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.receipt_prints
    ADD CONSTRAINT receipt_prints_sale_id_fkey FOREIGN KEY (sale_id) REFERENCES public.sales(id);


--
-- Name: return_items return_items_return_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.return_items
    ADD CONSTRAINT return_items_return_id_fkey FOREIGN KEY (return_id) REFERENCES public.returns(id);


--
-- Name: return_items return_items_sale_item_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.return_items
    ADD CONSTRAINT return_items_sale_item_id_fkey FOREIGN KEY (sale_item_id) REFERENCES public.sale_items(id);


--
-- Name: returns returns_exchange_sale_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.returns
    ADD CONSTRAINT returns_exchange_sale_id_fkey FOREIGN KEY (exchange_sale_id) REFERENCES public.sales(id);


--
-- Name: returns returns_sale_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.returns
    ADD CONSTRAINT returns_sale_id_fkey FOREIGN KEY (sale_id) REFERENCES public.sales(id);


--
-- Name: returns returns_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.returns
    ADD CONSTRAINT returns_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id);


--
-- Name: sale_items sale_items_product_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.sale_items
    ADD CONSTRAINT sale_items_product_id_fkey FOREIGN KEY (product_id) REFERENCES public.products(id);


--
-- Name: sale_items sale_items_sale_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.sale_items
    ADD CONSTRAINT sale_items_sale_id_fkey FOREIGN KEY (sale_id) REFERENCES public.sales(id);


--
-- Name: sales sales_customer_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.sales
    ADD CONSTRAINT sales_customer_id_fkey FOREIGN KEY (customer_id) REFERENCES public.customers(id);


--
-- Name: sales sales_shift_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.sales
    ADD CONSTRAINT sales_shift_id_fkey FOREIGN KEY (shift_id) REFERENCES public.shifts(id);


--
-- Name: sales sales_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.sales
    ADD CONSTRAINT sales_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id);


--
-- Name: shifts shifts_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.shifts
    ADD CONSTRAINT shifts_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id);


--
-- Name: stock_movements stock_movements_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stock_movements
    ADD CONSTRAINT stock_movements_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id);


--
-- Name: stock_movements stock_movements_product_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stock_movements
    ADD CONSTRAINT stock_movements_product_id_fkey FOREIGN KEY (product_id) REFERENCES public.products(id);


--
-- Name: stock_movements stock_movements_return_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stock_movements
    ADD CONSTRAINT stock_movements_return_id_fkey FOREIGN KEY (return_id) REFERENCES public.returns(id);


--
-- Name: stock_movements stock_movements_sale_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stock_movements
    ADD CONSTRAINT stock_movements_sale_id_fkey FOREIGN KEY (sale_id) REFERENCES public.sales(id);


--
-- PostgreSQL database dump complete
--

