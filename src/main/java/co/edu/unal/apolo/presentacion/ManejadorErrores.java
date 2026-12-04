package co.edu.unal.apolo.presentacion;

import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;

import co.edu.unal.apolo.servicios.RecursoNoEncontradoException;

/**
 * Convierte en una página amable, en lugar de un error del servidor:
 * <ul>
 *   <li>un recurso inexistente ({@link RecursoNoEncontradoException}) en un 404; y</li>
 *   <li>el choque de control optimista ({@link ObjectOptimisticLockingFailureException}),
 *       que ocurre cuando dos operadores toman o modifican el mismo caso a la vez, en un 409
 *       con un mensaje claro para el segundo operador (CU-03-HU-07).</li>
 * </ul>
 */
@ControllerAdvice
public class ManejadorErrores {

    @ExceptionHandler(RecursoNoEncontradoException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String noEncontrado(RecursoNoEncontradoException excepcion, Model model) {
        model.addAttribute("mensaje", excepcion.getMessage());
        return "no-encontrado";
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public String choqueDeConcurrencia(ObjectOptimisticLockingFailureException excepcion, Model model) {
        model.addAttribute("mensaje", "Otra persona tomo o modifico este caso mientras lo abrias. "
                + "Vuelve a la bandeja y abrelo de nuevo para ver el estado actual.");
        return "no-encontrado";
    }
}
