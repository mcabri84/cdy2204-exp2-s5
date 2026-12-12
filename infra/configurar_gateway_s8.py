#!/usr/bin/env python3
"""Planifica o aplica las rutas autenticadas de semana 8 usando AWS CLI."""
import argparse,json,pathlib,subprocess,datetime
p=argparse.ArgumentParser();p.add_argument('--apply',action='store_true');p.add_argument('--ip',required=True);p.add_argument('--backup',required=True)
a=p.parse_args()
def aws(*args):
    r=subprocess.run(['aws','--region','us-east-1',*args,'--output','json'],capture_output=True,text=True,check=True)
    return json.loads(r.stdout) if r.stdout.strip() else {}
api='74ah7suova';authorizer='93j9so'
routes=aws('apigatewayv2','get-routes','--api-id',api)['Items']
integrations=aws('apigatewayv2','get-integrations','--api-id',api)['Items']
stage=aws('apigatewayv2','get-stage','--api-id',api,'--stage-name','lab')
by_id={i['IntegrationId']:i for i in integrations}
by_route={r['RouteKey']:r for r in routes}
definition=json.loads((pathlib.Path(__file__).parent/'api-eventos.openapi.json').read_text())
plan=[]
for path,operations in definition['paths'].items():
    for method in operations:
        if method.upper() not in ['GET','POST','PUT','DELETE','PATCH']:continue
        key=method.upper()+' '+path
        route=by_route.get(key)
        plan.append({'ruta':key,'uri':'http://'+a.ip+':8080'+path,'accion':'actualizar' if route else 'crear','seguridad':'JWT eventos.access'})
print(json.dumps({'apply':a.apply,'api':api,'etapa':'lab','autoDeploy':stage.get('AutoDeploy'),'plan':plan},indent=2))
if not a.apply:raise SystemExit(0)
backup=pathlib.Path(a.backup)
if backup.exists():raise SystemExit('El backup ya existe; use otra ruta para conservar el original')
backup.write_text(json.dumps({'fecha':datetime.datetime.now(datetime.timezone.utc).isoformat(),'routes':routes,'integrations':integrations,'stage':stage},indent=2))
for item in plan:
    method,path=item['ruta'].split(' ',1)
    route=by_route.get(item['ruta'])
    if route:
        integration_id=route['Target'].split('/')[-1]
        aws('apigatewayv2','update-integration','--api-id',api,'--integration-id',integration_id,'--integration-uri',item['uri'])
        aws('apigatewayv2','update-route','--api-id',api,'--route-id',route['RouteId'],'--authorization-type','JWT','--authorizer-id',authorizer,'--authorization-scopes','eventos.access')
    else:
        integration=aws('apigatewayv2','create-integration','--api-id',api,'--integration-type','HTTP_PROXY','--integration-method',method,'--integration-uri',item['uri'],'--payload-format-version','1.0')
        aws('apigatewayv2','create-route','--api-id',api,'--route-key',item['ruta'],'--target','integrations/'+integration['IntegrationId'],'--authorization-type','JWT','--authorizer-id',authorizer,'--authorization-scopes','eventos.access')
if not stage.get('AutoDeploy'):
    deployment=aws('apigatewayv2','create-deployment','--api-id',api)
    aws('apigatewayv2','update-stage','--api-id',api,'--stage-name','lab','--deployment-id',deployment['DeploymentId'])
print(json.dumps({'resultado':'configuracion aplicada; faltan pruebas funcionales autenticadas'}))
