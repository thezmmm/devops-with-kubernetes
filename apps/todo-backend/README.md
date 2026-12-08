# Todo Backend

This service stores todo items in memory and exposes:

- `GET /todos` to fetch the current todo list
- `POST /todos` to add a new todo item

The app is intentionally simple and is used as the backend for the `todo-server` frontend app.

## GKE logs

Create a todo, then open Google Cloud Console → Logging → Logs Explorer. Filter with:

```text
resource.type="k8s_container"
resource.labels.namespace_name="project"
resource.labels.container_name="todo-backend"
textPayload:("Received POST /todos" OR "Created todo")
```

The application logs include the HTTP payload length, accepted todo text, and the created todo ID.
