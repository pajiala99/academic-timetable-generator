# Diagrams

| Diagram | Image | Source |
|---|---|---|
| System architecture | [architecture.png](architecture.png) | [architecture.dot](architecture.dot) (Graphviz) |
| Use cases | [use-case.png](use-case.png) | [use-case.puml](use-case.puml) |
| Domain model (classes) | [class-model.png](class-model.png) | [class-model.puml](class-model.puml) |
| Service, engine and DAO classes | [class.png](class.png) | [class.puml](class.puml) |
| Generating a timetable (activity) | [activity.png](activity.png) | [activity.puml](activity.puml) |
| One generation in the browser (sequence) | [sequence.png](sequence.png) | [sequence.puml](sequence.puml) |
| Database (ER) | [er.png](er.png) | [er.puml](er.puml) |

Re-render after a change:

```bash
plantuml -tpng -Sdpi=180 *.puml
dot -Tpng -Gdpi=200 architecture.dot -o architecture.png
```
