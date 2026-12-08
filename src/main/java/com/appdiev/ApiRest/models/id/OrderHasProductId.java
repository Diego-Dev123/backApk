package com.appdiev.ApiRest.models.id;



import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Objects;

@Data
@Embeddable
public class OrderHasProductId implements Serializable {
    @Column(name = "id_order")
    private Long idOrder;

    @Column(name = "id_product")
    private Long idProduct;

    public OrderHasProductId() {}

    public OrderHasProductId(Long idProduct, Long idOrder) {
        this.idProduct = idProduct;
        this.idOrder = idOrder;
    }

    @Override
    public boolean equals(Object obj){
        if(this == obj) return true;
        if (!(obj instanceof OrderHasProductId)) return false;
        OrderHasProductId orderHasProductId = (OrderHasProductId) obj;
        return Objects.equals(idProduct, orderHasProductId.idProduct) && Objects.equals(idOrder, orderHasProductId.idOrder);
    }

    @Override
    public int hashCode() {
        return Objects.hash(idProduct,idOrder);
    }
}
