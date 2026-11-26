package pe.imperiogym.model;

import jakarta.persistence.*;

@Entity
@Table(name = "operation_lock")
public class OperationLock {

    @Id
    public Integer id;
}
