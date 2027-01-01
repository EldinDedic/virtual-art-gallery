CREATE TABLE customer_wall (
    customer_id bigint PRIMARY KEY REFERENCES customer (id),
    height_cm numeric(14, 6) NOT NULL CHECK (height_cm > 0),
    width_cm numeric(14, 6) NOT NULL CHECK (width_cm > 0),
    image_key uuid NOT NULL UNIQUE
);
