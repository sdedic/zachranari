import type { RouteObject } from 'react-router';
import { Terrain } from '../components/Terrain';

export const homeRoutes: RouteObject[] = [{ index: true, element: <Terrain /> }];
